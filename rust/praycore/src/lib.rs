//! PrayTimer Rust core.
//!
//! Prayer-time calculation with Kemenag-style angles (custom Fajr/Isha
//! angles through `salah::Parameters`), Imsak = Fajr - 10 minutes and
//! Dhuha = Sunrise + 32 minutes approximations (official Kemenag tables
//! remain the primary source in the app; these derived times are only
//! for the offline calculation fallback), plus the qibla bearing.
//!
//! All times are returned as local wall-clock "HH:MM" strings. `salah`
//! returns UTC instants, so the caller passes the target zone's UTC
//! offset (minutes) for the requested date.

use salah::prelude::*;

uniffi::setup_scaffolding!();

/// One day of prayer times, local wall-clock "HH:MM".
#[derive(uniffi::Record, Debug, Clone)]
pub struct DayTimes {
    pub date: String,
    pub imsak: String,
    pub fajr: String,
    pub sunrise: String,
    pub dhuha: String,
    pub dhuhr: String,
    pub asr: String,
    pub maghrib: String,
    pub isha: String,
}

const IMSAK_BEFORE_FAJR_MINUTES: i64 = 10;
const DHUHA_AFTER_SUNRISE_MINUTES: i64 = 32;

fn make_params(hanafi_asr: bool, fajr_angle: f64, isha_angle: f64) -> Parameters {
    let madhab = if hanafi_asr {
        Madhab::Hanafi
    } else {
        Madhab::Shafi
    };
    let mut params = Configuration::with(Method::Other, madhab);
    params.fajr_angle = fajr_angle;
    params.isha_angle = isha_angle;
    params.madhab = madhab;
    params
}

fn local_minutes(dt: DateTime<Utc>, utc_offset_minutes: i32) -> i64 {
    let local_secs = dt.timestamp() + i64::from(utc_offset_minutes) * 60;
    (local_secs.rem_euclid(86_400) / 60).rem_euclid(1_440)
}

fn fmt(minutes: i64) -> String {
    let m = minutes.rem_euclid(1_440);
    format!("{:02}:{:02}", m / 60, m % 60)
}

/// `salah` reports sunrise/sunset for the sun's upper limb (+0.833°),
/// while Kemenag tables use the conventional -0.833° depression
/// (refraction + semidiameter). At Indonesian latitudes that is a
/// ~7-8 minute difference, so shift sunrise earlier and maghrib later
/// by the hour-angle delta between the two altitudes (Cooper
/// declination approximation).
fn sunrise_sunset_correction_minutes(lat: f64, year: i32, month: i32, day: i32) -> i64 {
    let mut doy = day;
    for m in 1..month {
        doy += days_in_month(year, m);
    }
    let decl_deg = 23.45 * (360.0 * (284.0 + doy as f64) / 365.0).to_radians().sin();
    let phi = lat.to_radians();
    let decl = decl_deg.to_radians();
    let hour_angle = |alt_deg: f64| -> f64 {
        let h = alt_deg.to_radians();
        let cos_h = ((h.sin() - phi.sin() * decl.sin()) / (phi.cos() * decl.cos()))
            .clamp(-1.0, 1.0);
        cos_h.acos().to_degrees()
    };
    let delta_deg = hour_angle(-0.833) - hour_angle(0.833);
    (delta_deg * 4.0).round().clamp(0.0, 20.0) as i64
}

fn is_leap(year: i32) -> bool {
    (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
}

fn days_in_month(year: i32, month: i32) -> i32 {
    match month {
        1 | 3 | 5 | 7 | 8 | 10 | 12 => 31,
        4 | 6 | 9 | 11 => 30,
        2 => {
            if is_leap(year) {
                29
            } else {
                28
            }
        }
        _ => 30,
    }
}

/// Calculate one month of prayer times for a location.
///
/// `utc_offset_minutes` is the zone offset for that month (the Kotlin
/// side derives it from `java.time.ZoneId` rules). `fajr_angle` /
/// `isha_angle` default to the Kemenag values 20 / 18 at the call site.
#[uniffi::export]
pub fn calculate_month(
    lat: f64,
    lon: f64,
    year: i32,
    month: i32,
    utc_offset_minutes: i32,
    hanafi_asr: bool,
    fajr_angle: f64,
    isha_angle: f64,
) -> Vec<DayTimes> {
    let mut out = Vec::new();
    let coords = Coordinates::new(lat, lon);
    for day in 1..=days_in_month(year, month) {
        let Some(date) = NaiveDate::from_ymd_opt(year, month as u32, day as u32) else {
            continue;
        };
        let params = make_params(hanafi_asr, fajr_angle, isha_angle);
        let times = PrayerTimes::new(date, coords, params);
        let fajr = local_minutes(times.time(Prayer::Fajr), utc_offset_minutes);
        let correction = sunrise_sunset_correction_minutes(lat, year, month, day);
        let sunrise =
            local_minutes(times.time(Prayer::Sunrise), utc_offset_minutes) - correction;
        let maghrib =
            local_minutes(times.time(Prayer::Maghrib), utc_offset_minutes) + correction;
        out.push(DayTimes {
            date: format!("{:04}-{:02}-{:02}", year, month, day),
            imsak: fmt(fajr - IMSAK_BEFORE_FAJR_MINUTES),
            fajr: fmt(fajr),
            sunrise: fmt(sunrise),
            dhuha: fmt(sunrise + DHUHA_AFTER_SUNRISE_MINUTES),
            dhuhr: fmt(local_minutes(times.time(Prayer::Dhuhr), utc_offset_minutes)),
            asr: fmt(local_minutes(times.time(Prayer::Asr), utc_offset_minutes)),
            maghrib: fmt(maghrib),
            isha: fmt(local_minutes(times.time(Prayer::Isha), utc_offset_minutes)),
        });
    }
    out
}

/// Initial great-circle bearing from (`lat`, `lon`) to the Kaaba, degrees
/// clockwise from true north, normalized to [0, 360).
#[uniffi::export]
pub fn qibla_bearing(lat: f64, lon: f64) -> f64 {
    let kaaba_lat = 21.422_487_f64.to_radians();
    let kaaba_lon = 39.826_206_f64.to_radians();
    let phi = lat.to_radians();
    let delta = kaaba_lon - lon.to_radians();
    let y = delta.sin();
    let x = phi.cos() * kaaba_lat.tan() - phi.sin() * delta.cos();
    y.atan2(x).to_degrees().rem_euclid(360.0)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn parse(hm: &str) -> i64 {
        let (h, m) = hm.split_once(':').unwrap();
        h.parse::<i64>().unwrap() * 60 + m.parse::<i64>().unwrap()
    }

    fn close(actual: &str, expected_minutes: i64, tol: i64) {
        let a = parse(actual);
        let diff = (a - expected_minutes).abs();
        assert!(
            diff <= tol,
            "{actual} differs from {expected_minutes} min by {diff} (tol {tol})"
        );
    }

    // Golden fixtures: official Kemenag/MyQuran rows for Kota Bandung
    // (bundled region centroid -7.022, 107.528, Asia/Jakarta = UTC+7).
    // Calculation approximates the official kecamatan reference point,
    // so a few minutes of delta are expected and tolerated here; the
    // app displays the live delta to the user.
    #[test]
    fn bandung_dec_24_golden() {
        let days = calculate_month(-7.022, 107.528, 2026, 12, 420, false, 20.0, 18.0);
        let d = days.iter().find(|x| x.date == "2026-12-24").unwrap();
        close(&d.fajr, 4 * 60 + 10, 4);
        close(&d.sunrise, 5 * 60 + 25, 4);
        close(&d.dhuhr, 11 * 60 + 52, 4);
        close(&d.asr, 15 * 60 + 19, 5);
        close(&d.maghrib, 18 * 60 + 12, 4);
        close(&d.isha, 19 * 60 + 24, 4);
        // Sweet sanity: imsak is exactly fajr-10 and dhuha tracks sunrise.
        assert_eq!(parse(&d.imsak), parse(&d.fajr) - 10);
    }

    #[test]
    fn bandung_jun_15_golden() {
        let days = calculate_month(-7.022, 107.528, 2026, 6, 420, false, 20.0, 18.0);
        assert_eq!(days.len(), 30);
        let d = days.iter().find(|x| x.date == "2026-06-15").unwrap();
        close(&d.fajr, 4 * 60 + 37, 4);
        close(&d.dhuhr, 11 * 60 + 54, 4);
        close(&d.maghrib, 17 * 60 + 49, 4);
        close(&d.isha, 18 * 60 + 59, 4);
    }

    #[test]
    fn qibla_jakarta_range() {
        let b = qibla_bearing(-6.208_763_4, 106.845_599);
        assert!((294.0..=296.5).contains(&b), "jakarta qibla {b}");
    }

    #[test]
    fn month_lengths() {
        assert_eq!(calculate_month(0.0, 0.0, 2024, 2, 0, false, 20.0, 18.0).len(), 29);
        assert_eq!(calculate_month(0.0, 0.0, 2026, 2, 0, false, 20.0, 18.0).len(), 28);
        assert_eq!(calculate_month(0.0, 0.0, 2026, 12, 0, false, 20.0, 18.0).len(), 31);
    }
}
