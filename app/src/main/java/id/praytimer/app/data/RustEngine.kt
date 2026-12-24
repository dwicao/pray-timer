package id.praytimer.app.data

import android.util.Log
import id.praytimer.app.domain.DaySchedule
import id.praytimer.app.uniffi.calculateMonth
import java.time.YearMonth

/**
 * Bridge to the Rust core (`libpraycore.so`, UniFFI-generated Kotlin
 * bindings). Every call is guarded: if the native library cannot load
 * (unsupported ABI, emulator without the .so), callers fall back to the
 * official table instead of crashing.
 */
object RustEngine {

    private const val TAG = "RustEngine"

    @Volatile
    private var availableCache: Boolean? = null

    fun month(
        lat: Double,
        lng: Double,
        yearMonth: YearMonth,
        utcOffsetMinutes: Int,
        hanafiAsr: Boolean,
        fajrAngle: Double = 20.0,
        ishaAngle: Double = 18.0
    ): List<DaySchedule>? {
        return try {
            val days = calculateMonth(
                lat, lng,
                yearMonth.year, yearMonth.monthValue,
                utcOffsetMinutes, hanafiAsr,
                fajrAngle, ishaAngle
            )
            availableCache = true
            days.map { d ->
                DaySchedule(
                    date = d.date,
                    imsak = d.imsak,
                    subuh = d.fajr,
                    terbit = d.sunrise,
                    dhuha = d.dhuha,
                    dzuhur = d.dhuhr,
                    ashar = d.asr,
                    maghrib = d.maghrib,
                    isya = d.isha,
                    source = "Hitung Rust • Kemenag 20°/18°"
                )
            }
        } catch (t: Throwable) {
            availableCache = false
            Log.w(TAG, "Rust core unavailable, calculation fallback disabled", t)
            null
        }
    }

    fun isAvailable(): Boolean {
        availableCache?.let { return it }
        val probe = month(0.0, 0.0, YearMonth.of(2026, 1), 0, false)
        return probe != null
    }

    fun qiblaBearing(lat: Double, lng: Double): Double? = try {
        id.praytimer.app.uniffi.qiblaBearing(lat, lng)
    } catch (t: Throwable) {
        Log.w(TAG, "Rust qibla unavailable", t)
        null
    }
}
