package com.personal.autocheckin

import android.annotation.SuppressLint
import android.content.Context

// Tiny state commits must survive immediate process death after scheduling or locking.
@SuppressLint("ApplySharedPref")
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    init {
        if (prefs.getInt("scheduleVersion", 0) < 2) {
            // Preserve the old master switch/time and add the requested 18:00 evening slot.
            prefs.edit().putInt("scheduleVersion", 2)
                .putBoolean("clock_in.enabled", true)
                .putInt("clock_in.hour", prefs.getInt("hour", 8))
                .putInt("clock_in.minute", prefs.getInt("minute", 30))
                .putBoolean("clock_out.enabled", true)
                .putInt("clock_out.hour", 18).putInt("clock_out.minute", 0)
                .remove("hour").remove("minute").remove("scheduledAt").commit()
        }
        if (prefs.getInt("scheduleVersion", 0) < 3) {
            // The evening slot now holds the fallback time; default 18:30 and drop times picked
            // before the random model so the next schedule picks fresh random values.
            prefs.edit().putInt("scheduleVersion", 3)
                .putInt("clock_out.hour", 18).putInt("clock_out.minute", 30)
                .remove("clock_in.scheduledAt").remove("clock_out.scheduledAt")
                .remove("derivedEveningAt").commit()
        }
    }
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) { prefs.edit().putBoolean("enabled", value).commit() }
    fun schedule(slot: PunchSlot): PunchSchedule = PunchSchedule(
        slot,
        prefs.getBoolean("${slot.key}.enabled", true),
        prefs.getInt("${slot.key}.hour", slot.defaultHour),
        prefs.getInt("${slot.key}.minute", slot.defaultMinute),
    )
    val schedules: List<PunchSchedule> get() = PunchSlot.entries.map(::schedule)
    fun saveSchedule(schedule: PunchSchedule) {
        val prefix = schedule.slot.key
        prefs.edit().putBoolean("$prefix.enabled", schedule.enabled)
            .putInt("$prefix.hour", schedule.hour).putInt("$prefix.minute", schedule.minute).commit()
    }

    /** Random offset window shared by both slots, in minutes. */
    var randomMinutes: Int
        get() = prefs.getInt("randomMinutes", ScheduleTime.DEFAULT_RANDOM_MINUTES)
        set(value) { prefs.edit().putInt("randomMinutes", value.coerceIn(0, 30)).commit() }

    /** Extra dates to skip besides weekends and statutory holidays, one yyyy-MM-dd per line. */
    val extraSkipDates: Set<java.time.LocalDate>
        get() = prefs.getString("extraSkipDates", "")!!.lines()
            .map(String::trim).filter(String::isNotEmpty)
            .mapNotNull { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }.toSet()
    fun saveExtraSkipDates(dates: List<java.time.LocalDate>) {
        prefs.edit().putString("extraSkipDates", dates.joinToString("\n") { it.toString() }).commit()
    }

    /** Evening time derived from a detected morning success; 0 when none is pending. */
    var derivedEveningAt: Long
        get() = prefs.getLong("derivedEveningAt", 0)
        set(value) { prefs.edit().putLong("derivedEveningAt", value).commit() }
    fun scheduledAt(slot: PunchSlot): Long = prefs.getLong("${slot.key}.scheduledAt", 0)
    fun setScheduledAt(slot: PunchSlot, value: Long) {
        prefs.edit().putLong("${slot.key}.scheduledAt", value).commit()
    }
    /** Last alarm actually delivered, so the UI can show planned vs real time. */
    var lastAlarmPlanned: Long
        get() = prefs.getLong("lastAlarmPlanned", 0)
        set(value) { prefs.edit().putLong("lastAlarmPlanned", value).commit() }
    var lastAlarmActual: Long
        get() = prefs.getLong("lastAlarmActual", 0)
        set(value) { prefs.edit().putLong("lastAlarmActual", value).commit() }
    /** Diagnostic alarm (no task) so delivery can be checked without punching. */
    var lastProbePlanned: Long
        get() = prefs.getLong("lastProbePlanned", 0)
        set(value) { prefs.edit().putLong("lastProbePlanned", value).commit() }
    var lastProbeActual: Long
        get() = prefs.getLong("lastProbeActual", 0)
        set(value) { prefs.edit().putLong("lastProbeActual", value).commit() }
    var activeRunLabel: String
        get() = prefs.getString("activeRunLabel", "任务")!!
        set(value) { prefs.edit().putString("activeRunLabel", value).commit() }
    var activeRun: String?
        get() = prefs.getString("activeRun", null)
        set(value) { prefs.edit().putString("activeRun", value).commit() }
    val keywords: List<String>
        get() = prefs.getString("keywords", "打卡成功")!!.lines().map(String::trim).filter(String::isNotEmpty)
    val click: ClickConfig
        get() = ClickConfig(
            prefs.getBoolean("clickEnabled", false), prefs.getString("text", "")!!,
            prefs.getString("description", "")!!, prefs.getString("resourceId", "")!!,
            prefs.getBoolean("coordinateEnabled", false), prefs.getInt("x", 0), prefs.getInt("y", 0),
            prefs.getInt("width", 0), prefs.getInt("height", 0), prefs.getInt("rotation", 0),
        )
    fun saveAdvanced(keywords: List<String>, click: ClickConfig) {
        require(keywords.isNotEmpty() && keywords.all { it.isNotBlank() })
        prefs.edit().putString("keywords", keywords.joinToString("\n"))
            .putBoolean("clickEnabled", click.enabled).putString("text", click.text)
            .putString("description", click.description).putString("resourceId", click.resourceId)
            .putBoolean("coordinateEnabled", click.coordinateEnabled)
            .putInt("x", click.x).putInt("y", click.y).putInt("width", click.width)
            .putInt("height", click.height).putInt("rotation", click.rotation).commit()
    }
}
