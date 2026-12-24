package id.praytimer.app.data

import android.content.Context
import id.praytimer.app.domain.Prayer

/**
 * All user settings in SharedPreferences. Doubles are stored as strings
 * (SharedPreferences has no Double type). This class is the single
 * source of truth read by UI, scheduler, receivers and the widget.
 */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("pengaturan", Context.MODE_PRIVATE)

    // ---- Location selection -------------------------------------------------
    var mode: String
        get() = sp.getString("mode", "region") ?: "region"
        set(v) = sp.edit().putString("mode", v).apply()

    var regionId: String?
        get() = sp.getString("regionId", null)
        set(v) = sp.edit().putString("regionId", v).apply()

    var regionName: String?
        get() = sp.getString("regionName", null)
        set(v) = sp.edit().putString("regionName", v).apply()

    var regionProvince: String?
        get() = sp.getString("regionProvince", null)
        set(v) = sp.edit().putString("regionProvince", v).apply()

    var regionTz: String
        get() = sp.getString("regionTz", "Asia/Jakarta") ?: "Asia/Jakarta"
        set(v) = sp.edit().putString("regionTz", v).apply()

    var regionLat: Double?
        get() = sp.getString("regionLat", null)?.toDoubleOrNull()
        set(v) = sp.edit().putString("regionLat", v?.toString()).apply()

    var regionLng: Double?
        get() = sp.getString("regionLng", null)?.toDoubleOrNull()
        set(v) = sp.edit().putString("regionLng", v?.toString()).apply()

    var manualLat: Double?
        get() = sp.getString("manualLat", null)?.toDoubleOrNull()
        set(v) = sp.edit().putString("manualLat", v?.toString()).apply()

    var manualLng: Double?
        get() = sp.getString("manualLng", null)?.toDoubleOrNull()
        set(v) = sp.edit().putString("manualLng", v?.toString()).apply()

    var manualTz: String
        get() = sp.getString("manualTz", "Asia/Jakarta") ?: "Asia/Jakarta"
        set(v) = sp.edit().putString("manualTz", v).apply()

    var gpsLat: Double?
        get() = sp.getString("gpsLat", null)?.toDoubleOrNull()
        set(v) = sp.edit().putString("gpsLat", v?.toString()).apply()

    var gpsLng: Double?
        get() = sp.getString("gpsLng", null)?.toDoubleOrNull()
        set(v) = sp.edit().putString("gpsLng", v?.toString()).apply()

    var gpsRegionId: String?
        get() = sp.getString("gpsRegionId", null)
        set(v) = sp.edit().putString("gpsRegionId", v).apply()

    var gpsRegionName: String?
        get() = sp.getString("gpsRegionName", null)
        set(v) = sp.edit().putString("gpsRegionName", v).apply()

    var gpsRegionTz: String?
        get() = sp.getString("gpsRegionTz", null)
        set(v) = sp.edit().putString("gpsRegionTz", v).apply()

    /** True when the region resolved from GPS is close enough to use its official table. */
    var gpsUseOfficial: Boolean
        get() = sp.getBoolean("gpsUseOfficial", false)
        set(v) = sp.edit().putBoolean("gpsUseOfficial", v).apply()

    // ---- Village (desa) selection ------------------------------------------
    var desaName: String?
        get() = sp.getString("desaName", null)
        set(v) = sp.edit().putString("desaName", v).apply()

    var desaLat: Double?
        get() = sp.getString("desaLat", null)?.toDoubleOrNull()
        set(v) = sp.edit().putString("desaLat", v?.toString()).apply()

    var desaLng: Double?
        get() = sp.getString("desaLng", null)?.toDoubleOrNull()
        set(v) = sp.edit().putString("desaLng", v?.toString()).apply()

    var desaTz: String
        get() = sp.getString("desaTz", "Asia/Jakarta") ?: "Asia/Jakarta"
        set(v) = sp.edit().putString("desaTz", v).apply()

    /** Parent regency's official-table id (reference/delta only), if matched. */
    var desaRegionId: String?
        get() = sp.getString("desaRegionId", null)
        set(v) = sp.edit().putString("desaRegionId", v).apply()

    var desaRegionName: String?
        get() = sp.getString("desaRegionName", null)
        set(v) = sp.edit().putString("desaRegionName", v).apply()

    val hasLocation: Boolean
        get() = when (mode) {
            "manual" -> manualLat != null && manualLng != null
            "gps" -> gpsLat != null && gpsLng != null
            "desa" -> desaLat != null && desaLng != null
            else -> regionId != null
        }

    // ---- Calculation & reminders -------------------------------------------
    var hanafiAsr: Boolean
        get() = sp.getBoolean("hanafiAsr", false)
        set(v) = sp.edit().putBoolean("hanafiAsr", v).apply()

    var masterReminder: Boolean
        get() = sp.getBoolean("masterReminder", true)
        set(v) = sp.edit().putBoolean("masterReminder", v).apply()

    var leadMinutes: Int
        get() = sp.getInt("leadMinutes", 0)
        set(v) = sp.edit().putInt("leadMinutes", v).apply()

    fun prayerEnabled(p: Prayer): Boolean {
        val fallback = p in Prayer.FARD
        return sp.getBoolean("enabled_${p.name}", fallback)
    }

    fun setPrayerEnabled(p: Prayer, enabled: Boolean) {
        sp.edit().putBoolean("enabled_${p.name}", enabled).apply()
    }

    fun offsetMinutes(p: Prayer): Int = sp.getInt("offset_${p.name}", 0)

    fun setOffsetMinutes(p: Prayer, minutes: Int) {
        sp.edit().putInt("offset_${p.name}", minutes.coerceIn(-15, 15)).apply()
    }

    fun allOffsets(): Map<Prayer, Int> = Prayer.values().associateWith { offsetMinutes(it) }

    var audioUri: String?
        get() = sp.getString("audioUri", null)
        set(v) = sp.edit().putString("audioUri", v).apply()

    var audioTitle: String?
        get() = sp.getString("audioTitle", null)
        set(v) = sp.edit().putString("audioTitle", v).apply()

    var themeMode: String
        get() = sp.getString("themeMode", "sistem") ?: "sistem"
        set(v) = sp.edit().putString("themeMode", v).apply()

    // ---- Widget snapshot (written by app/scheduler, read by Glance) --------
    var widgetPrayerName: String?
        get() = sp.getString("widgetPrayer", null)
        set(v) = sp.edit().putString("widgetPrayer", v).apply()

    var widgetPrayerTime: String?
        get() = sp.getString("widgetTime", null)
        set(v) = sp.edit().putString("widgetTime", v).apply()

    var widgetLocationLabel: String?
        get() = sp.getString("widgetLoc", null)
        set(v) = sp.edit().putString("widgetLoc", v).apply()
}
