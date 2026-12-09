package com.personal.autocheckin

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

object AlarmScheduler {
    const val FULL_TEST_DELAY_MS = 5_000L
    const val PROBE_DELAY_MS = 60_000L
    private const val TEST_REQUEST_CODE_OFFSET = 1_000
    private const val EXTRA_REQUEST_CODE_OFFSET = 2_000
    private const val PROBE_REQUEST_CODE = 3_000
    private const val TEST_ACTION = "com.personal.autocheckin.RUN_TEST"
    private const val PROBE_ACTION = "com.personal.autocheckin.PROBE"
    private const val EXTRA_ACTION_PREFIX = "com.personal.autocheckin.RUN_EXTRA."

    private fun pending(context: Context, slot: PunchSlot, at: Long = 0) = PendingIntent.getBroadcast(
        context, slot.requestCode, Intent(context, AlarmReceiver::class.java)
            .setAction("com.personal.autocheckin.RUN.${slot.key}")
            .putExtra("slot", slot.key).putExtra("scheduledAt", at),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun extraPending(context: Context, slot: PunchSlot, at: Long = 0) = PendingIntent.getBroadcast(
        context, slot.requestCode + EXTRA_REQUEST_CODE_OFFSET,
        Intent(context, AlarmReceiver::class.java).setAction("$EXTRA_ACTION_PREFIX${slot.key}")
            .putExtra("slot", slot.key).putExtra("scheduledAt", at),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** One follow-up round, one hour after the evening alarm that ended unconfirmed. */
    fun scheduleExtra(context: Context, slot: PunchSlot, alarmAtMillis: Long): Long? {
        val settings = SettingsStore(context)
        val config = settings.schedule(slot)
        if (!settings.enabled || !config.enabled || !Permissions.exact(context)) return null
        val millis = ScheduleTime.extraAfter(alarmAtMillis, RetryPlan.EXTRA_DELAY_MINUTES)
        if (millis <= System.currentTimeMillis() + 3 * 60_000L) return null
        return try {
            val open = PendingIntent.getActivity(context, 101, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            context.getSystemService(AlarmManager::class.java)
                .setAlarmClock(AlarmManager.AlarmClockInfo(millis, open), extraPending(context, slot, millis))
            RunLog.write(context, null, "EXTRA_SCHEDULED", "${slot.label}：追加轮次安排在 ${Instant.ofEpochMilli(millis)}")
            millis
        } catch (e: SecurityException) {
            RunLog.write(context, null, "EXTRA_ERROR", "${slot.label}：追加轮次安排失败：${e.javaClass.simpleName}")
            null
        }
    }

    fun cancelExtra(context: Context, slot: PunchSlot) {
        val pending = PendingIntent.getBroadcast(context, slot.requestCode + EXTRA_REQUEST_CODE_OFFSET,
            Intent(context, AlarmReceiver::class.java).setAction("$EXTRA_ACTION_PREFIX${slot.key}"),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(pending)
        pending.cancel()
    }

    private fun testPending(context: Context, slot: PunchSlot) = PendingIntent.getBroadcast(
        context, slot.requestCode + TEST_REQUEST_CODE_OFFSET,
        Intent(context, AlarmReceiver::class.java).setAction(TEST_ACTION).putExtra("slot", slot.key),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun probePending(context: Context, at: Long) = PendingIntent.getBroadcast(
        context, PROBE_REQUEST_CODE,
        Intent(context, AlarmReceiver::class.java).setAction(PROBE_ACTION).putExtra("scheduledAt", at),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Diagnostic alarm: proves an exact alarm still arrives after the screen is turned off. */
    fun scheduleProbe(context: Context): Long? {
        val at = System.currentTimeMillis() + PROBE_DELAY_MS
        return try {
            val open = PendingIntent.getActivity(context, 103, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            context.getSystemService(AlarmManager::class.java)
                .setAlarmClock(AlarmManager.AlarmClockInfo(at, open), probePending(context, at))
            RunLog.write(context, null, "PROBE_SCHEDULED", "诊断闹钟：计划 $at，约 1 分钟后触发")
            at
        } catch (e: SecurityException) {
            RunLog.write(context, null, "PROBE_ERROR", "诊断闹钟安排失败：${e.javaClass.simpleName}")
            null
        }
    }

    fun scheduleFullTest(context: Context, slot: PunchSlot): Boolean = try {
        val at = System.currentTimeMillis() + FULL_TEST_DELAY_MS
        val open = PendingIntent.getActivity(context, 102 + slot.requestCode,
            Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Use the same user-visible alarm-clock path as production. Honor delays an
        // ordinary exact-while-idle alarm until the user manually turns the screen on.
        context.getSystemService(AlarmManager::class.java)
            .setAlarmClock(AlarmManager.AlarmClockInfo(at, open), testPending(context, slot))
        RunLog.write(context, null, "TEST_SCHEDULED", "${slot.label}：5 秒后开始亮屏、启动目标应用、等待结果并锁屏")
        true
    } catch (e: SecurityException) {
        RunLog.write(context, null, "START_ERROR", "${slot.label}完整流程测试安排失败：${e.javaClass.simpleName}")
        false
    }

    fun cancelLegacy(context: Context) {
        val old = PendingIntent.getBroadcast(context, 100,
            Intent(context, AlarmReceiver::class.java).setAction("com.personal.autocheckin.RUN"),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(old)
        old.cancel()
    }

    fun cancel(context: Context, slot: PunchSlot) {
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, slot))
        cancelExtra(context, slot)
        SettingsStore(context).apply {
            setScheduledAt(slot, 0)
            if (slot == PunchSlot.CLOCK_OUT) derivedEveningAt = 0
        }
    }

    fun cancel(context: Context) {
        cancelLegacy(context)
        PunchSlot.entries.forEach { cancel(context, it) }
    }

    fun schedule(context: Context): Boolean {
        val settings = SettingsStore(context)
        cancelLegacy(context)
        if (!settings.enabled || !Permissions.exact(context)) {
            cancel(context)
            return false
        }
        // Evaluate both; a failure must not short-circuit updating the other alarm.
        val results = PunchSlot.entries.map { schedule(context, it) }
        return results.all { it } && settings.schedules.any { it.enabled }
    }

    fun schedule(context: Context, slot: PunchSlot): Boolean {
        val settings = SettingsStore(context)
        val config = settings.schedule(slot)
        if (!settings.enabled || !config.enabled || !Permissions.exact(context)) {
            cancel(context, slot)
            return !config.enabled
        }
        val now = ZonedDateTime.now()
        val randomMinutes = settings.randomMinutes
        val at = when (slot) {
            PunchSlot.CLOCK_IN -> {
                val base = ScheduleTime.nextOccurrence(now, config.hour, config.minute)
                val stored = settings.scheduledAt(slot)
                val storedAt = if (stored > 0) Instant.ofEpochMilli(stored).atZone(ZoneId.systemDefault()) else null
                // Keep the minute already chosen for that day so reopening the app does not reshuffle it.
                if (storedAt != null && !storedAt.isBefore(base) && !storedAt.isAfter(base.plusMinutes(randomMinutes.toLong())) && storedAt.isAfter(now)) storedAt
                else ScheduleTime.withRandom(base, randomMinutes)
            }
            PunchSlot.CLOCK_OUT -> {
                val derived = settings.derivedEveningAt
                val derivedAt = if (derived > 0) Instant.ofEpochMilli(derived).atZone(ZoneId.systemDefault()) else null
                if (derivedAt != null && derivedAt.isAfter(now.plusMinutes(1))) derivedAt
                else {
                    val base = ScheduleTime.nextOccurrence(now, config.hour, config.minute)
                    val stored = settings.scheduledAt(slot)
                    val storedAt = if (stored > 0) Instant.ofEpochMilli(stored).atZone(ZoneId.systemDefault()) else null
                    if (storedAt != null && !storedAt.isBefore(base) && !storedAt.isAfter(base.plusMinutes(randomMinutes.toLong())) && storedAt.isAfter(now)) storedAt
                    else ScheduleTime.withRandom(base, randomMinutes)
                }
            }
        }
        val millis = at.toInstant().toEpochMilli()
        return try {
            val showTask = PendingIntent.getActivity(context, 101, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            // ColorOS batches setExactAndAllowWhileIdle. Each alarm clock stays independently exact.
            context.getSystemService(AlarmManager::class.java)
                .setAlarmClock(AlarmManager.AlarmClockInfo(millis, showTask), pending(context, slot, millis))
            settings.setScheduledAt(slot, millis)
            true
        } catch (e: SecurityException) {
            cancel(context, slot)
            RunLog.write(context, null, "SCHEDULE_ERROR", "${slot.label}：${e.javaClass.simpleName}")
            MailQueue.enqueue(context, "${MailText.task(slot)}: schedule failed",
                "The exact alarm could not be scheduled. Check the alarm permission and schedule settings.")
            false
        }
    }

    /** Evening time: later of (morning success + 8 h 1 min) and the configured time, then random. */
    fun scheduleEveningFromSuccess(context: Context): Long? {
        val settings = SettingsStore(context)
        val config = settings.schedule(PunchSlot.CLOCK_OUT)
        if (!settings.enabled || !config.enabled) return null
        val derived = ScheduleTime.eveningFromSuccess(
            ZonedDateTime.now(), config.hour, config.minute, settings.randomMinutes,
        ).toInstant().toEpochMilli()
        settings.derivedEveningAt = derived
        schedule(context, PunchSlot.CLOCK_OUT)
        RunLog.write(context, null, "EVENING_DERIVED",
            "下班卡按上班成功时间计算：${Instant.ofEpochMilli(derived).atZone(ZoneId.systemDefault())}")
        return derived
    }

    /** Battery-only report used on weekends and holidays; no task is started. */
    fun reportNonWorkday(context: Context, slot: PunchSlot) {
        val subject = if (slot == PunchSlot.CLOCK_IN) "Morning battery report" else "Evening battery report"
        MailQueue.enqueue(context, subject,
            "No task today (weekend or holiday). Battery status only; nothing was launched.")
        RunLog.write(context, null, "HOLIDAY_REPORT", "${slot.label}：非工作日，已发送电量报告")
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "com.personal.autocheckin.PROBE") {
            // Diagnostic only: no task, no target app; just measure delivery and wake the screen briefly.
            val at = intent.getLongExtra("scheduledAt", 0)
            val now = System.currentTimeMillis()
            val delay = now - at
            SettingsStore(context).apply {
                lastProbePlanned = at
                lastProbeActual = now
            }
            RunLog.write(context, null, "PROBE_ALARM", "诊断闹钟：计划=$at；触发偏差=${delay}ms")
            try {
                @Suppress("DEPRECATION")
                context.getSystemService(PowerManager::class.java)
                    .newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "Helper:probe")
                    .acquire(8_000L)
            } catch (_: Exception) {
                // The delivery itself is already logged; a wake failure is not fatal for the probe.
            }
            return
        }
        val slot = PunchSlot.fromKey(intent.getStringExtra("slot")) ?: return
        if (intent.action == "com.personal.autocheckin.RUN_TEST") {
            RunLog.write(context, null, "TEST_ALARM", "${slot.label}：5 秒倒计时结束，开始完整亮屏流程")
            try {
                context.startForegroundService(Intent(context, CheckinService::class.java)
                    .putExtra("source", "manual_delayed").putExtra("slot", slot.key))
            } catch (e: Exception) {
                RunLog.write(context, null, "START_ERROR", "${slot.label}完整流程测试启动失败：${e.javaClass.simpleName}")
            }
            return
        }
        val settings = SettingsStore(context)
        val at = intent.getLongExtra("scheduledAt", 0)
        val workday = WorkCalendar.isWorkday(LocalDate.now(), settings.extraSkipDates)
        if (intent.action?.startsWith("com.personal.autocheckin.RUN_EXTRA.") == true) {
            // The follow-up round never reschedules itself; a stale one is dropped after the window.
            if (!settings.enabled || !settings.schedule(slot).enabled || !workday) return
            val delay = System.currentTimeMillis() - at
            settings.lastAlarmPlanned = at
            settings.lastAlarmActual = System.currentTimeMillis()
            RunLog.write(context, null, "EXTRA_ALARM", "${slot.label}：追加轮次触发，偏差=${delay}ms")
            if (at == 0L || delay !in 0..300_000L) {
                RunLog.write(context, null, "EXTRA_MISSED", "${slot.label}：追加轮次偏差 ${delay / 1000} 秒，不补执行")
                return
            }
            try {
                context.startForegroundService(Intent(context, CheckinService::class.java)
                    .putExtra("source", "extra").putExtra("slot", slot.key).putExtra("scheduledAt", at))
            } catch (e: Exception) {
                RunLog.write(context, null, "START_ERROR", "${slot.label}：追加轮次启动失败：${e.javaClass.simpleName}")
                MailQueue.enqueue(context, "${MailText.task(slot)}: start failed",
                    "The follow-up round could not start (${e.javaClass.simpleName}). Check background-run permissions.")
            }
            return
        }
        if (!settings.enabled || !settings.schedule(slot).enabled || at == 0L || at != settings.scheduledAt(slot)) return
        // Advance only this slot, so the other slot keeps its own schedule.
        if (slot == PunchSlot.CLOCK_OUT) settings.derivedEveningAt = 0
        AlarmScheduler.schedule(context, slot)
        val delay = System.currentTimeMillis() - at
        settings.lastAlarmPlanned = at
        settings.lastAlarmActual = System.currentTimeMillis()
        RunLog.write(context, null, "ALARM", "${slot.label}：计划时间=$at；触发偏差=${delay}ms")
        if (!workday) {
            AlarmScheduler.reportNonWorkday(context, slot)
            return
        }
        if (delay !in 0..300_000L) {
            RunLog.write(context, null, "MISSED", "${slot.label}：闹钟偏差 ${delay / 1000} 秒，超过 5 分钟窗口，不补执行")
            MailQueue.enqueue(context, "${MailText.task(slot)}: missed",
                "The alarm fired ${delay / 1000} s late, outside the execution window, so this task was skipped. Verify manually.")
            return
        }
        try {
            context.startForegroundService(Intent(context, CheckinService::class.java)
                .putExtra("source", "alarm").putExtra("slot", slot.key).putExtra("scheduledAt", at))
        } catch (e: Exception) {
            RunLog.write(context, null, "START_ERROR", "${slot.label}：前台服务启动失败：${e.javaClass.simpleName}")
            MailQueue.enqueue(context, "${MailText.task(slot)}: start failed",
                "The foreground service could not start (${e.javaClass.simpleName}). Check background-run permissions.")
        }
    }
}

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val settings = SettingsStore(context)
        if (settings.enabled) {
            val ok = AlarmScheduler.schedule(context)
            RunLog.write(context, null, "RESCHEDULE", "${intent.action}，上下班任务重新调度${if (ok) "成功" else "失败：检查权限和时段配置"}")
        }
    }
}
