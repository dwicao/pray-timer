# Waktu Salat (PrayTimer)

Aplikasi Android jadwal salat **Bahasa Indonesia**: Kotlin (Jetpack Compose + Material 3) dengan core perhitungan Rust (crate `salah`, diikat ke Kotlin via UniFFI).

**Semua build dilakukan 100% oleh GitHub Actions CI** — tidak ada build lokal. Push ke `main` menjalankan `cargo test`, build Rust untuk Android (`cargo-ndk`), generate binding UniFFI, unit test + lint + APK debug. Tag `v*` membangun APK release yang ditandatangani dengan **kunci uji publik AOSP (`testkey`)** lalu mengunggahnya ke GitHub Release. Kunci itu memang publik dan tidak aman — cocok hanya untuk sideload/uji coba, bukan rilis produksi Play Store.

## Fitur

- **Beranda**: salat berikutnya, hitung mundur detik, progress waktu berjalan, jadwal hari ini (highlight salat berlangsung & berikutnya), tanggal Masehi + Hijriah hisab tabel.
- **Empat mode lokasi**:
  - *Kabupaten/Kota* — autocomplete offline dari 517 wilayah (ID resmi MyQuran/Kemenag + koordinat & provinsi gabungan dataset administratif).
  - *Desa/Kelurahan* — autocomplete offline dari ±80 ribu desa (indeks ringkas `assets/desa.json.gz` 0,85 MB hasil `tools/generate_desa.py`); jadwal dihitung Rust dari titik desa, jadwal resmi kabupaten induk tampil sebagai pembanding.
  - *Koordinat manual* — desimal atau DMS (`6°55'18"S`), zona WIB/WITA/WIT, atau **ketuk titiknya di peta** (picker OpenStreetMap/osmdroid, tetap berfungsi offline untuk koordinat).
  - *GPS* — `LocationManager`; bila ≤30 km dari pusat wilayah, jadwal resmi wilayah itu dipakai, selain itu hitung Rust dari koordinat GPS.
- **Kalender Hijriah** — grid bulan Hijriah (tabular sipil, konsisten dengan tanggal di Beranda), penanda hari besar Islam, detail jadwal salat per tanggal, dan konverter Hijriah↔Masehi dua arah. Tanggal resmi Kemenag (sidang isbat/SIHAT) dapat berbeda ±1 hari; API resmi SIHAT memerlukan token pengembang.
- **Jadwal sebulan**: tabel bulanan per sumber aktif, cache offline Room, sinkron ulang manual.
- **Sumber transparan**: utama jadwal resmi **Kemenag RI (Bimas Islam)** via MyQuran API v3 (`/jadwal/{id}` harian & `/{yyyy-MM}` bulanan, terverifikasi); cadangan offline hitung Rust sudut Kemenag (Fajr 20°, Isya 18°, Imsak = Subuh−10); layar Pengaturan membandingkan Kemenag vs Rust vs Aladhan API metode Kemenag (id 20).
- **Kiblat**: bearing Rust/Kotlin + kompas sensor magnetik.
- **Pengingat adzan**: alarm persis (`AlarmManager`, fallback tidak persis + prompt izin), jadwal ulang setelah reboot, lead-time 0–15 menit, aktif/nonaktif per salat, suara adzan pilihan pengguna, offset kalibrasi −15…+15 menit per salat, madhab Ashar Syafi'i/Hanafi.
- **Widget** home-screen Glance: salat berikutnya.
- Tema Sistem/Terang/Gelap (Material You dinamis di Android 12+).

Catatan ketepatan: mode hitung memakai titik referensi koordinat wilayah (bukan per kecamatan seperti SIHAT), jadi dapat bergeser beberapa menit dari jadwal resmi — aplikasi menampilkan sumbernya dan menyediakan offset kalibrasi. Imsak/Dhuha pada mode hitung adalah pendekatan (Subuh−10, Terbit+32). Hijriah memakai tabel hisab sipil, dapat berbeda ±1 hari dari rukyat resmi.

## Struktur

```
rust/praycore/          # core Rust: calculate_month, qibla_bearing (+ golden tests Kemenag)
app/src/main/java/.../  # Kotlin: ui/ data/ domain/ reminder/ widget/
app/src/main/assets/regions.json   # 517 wilayah (MyQuran id + koordinat dataset administratif)
.github/workflows/ci.yml           # satu-satunya jalur build & rilis
```

Binding UniFFI dan `.so` Android dihasilkan CI ke `app/src/main/java/id/praytimer/app/uniffi/` dan `app/src/main/jniLibs/` (ter-gitignore). Gradle wrapper juga dibuat oleh CI.

## Rilis

```bash
git tag v1.0.0 && git push origin v1.0.0   # CI menandatangani (AOSP testkey) & mengunggah APK ke Release
```

## Kredit data

- Jadwal: Kementerian Agama RI — Ditjen Bimas Islam (SIHAT), disalurkan melalui MyQuran API.
- Koordinat/provinsi wilayah dan desa: open-admin-data/indonesia-administrative-divisions (indeks desa digenerate oleh `tools/generate_desa.py`).
- Peta: © OpenStreetMap contributors, dirender osmdroid.
- Pembanding opsional: Aladhan Prayer Times API (metode 20, Kemenag).
- 12 dari 517 wilayah kepulauan/khusus belum memiliki koordinat titik pusat; jadwal resmi berdasarkan ID tetap berfungsi, mode hitung/GPS-terdekat untuk wilayah itu memakai koordinat manual/GPS pengguna.
