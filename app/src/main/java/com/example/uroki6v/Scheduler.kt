package com.example.uroki6v

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Следит за временем: обновляет виджет на границах уроков,
 * в школьное время запускает сервис с уведомлением.
 */
object Scheduler {
    const val ACTION_TICK = "com.example.uroki6v.TICK"

    fun sync(ctx: Context) {
        val app = ctx.applicationContext
        val now = System.currentTimeMillis()
        WidgetRenderer.updateAll(app, now)
        if (Prefs.notifyEnabled(app) && Schedule.isSchoolWindow(now)) {
            try {
                ContextCompat.startForegroundService(app, Intent(app, LessonService::class.java))
            } catch (e: Exception) {
                // Android не разрешил запуск из фона — попробуем на следующем событии
            }
        }
        scheduleNext(app, now)
    }

    fun scheduleNext(ctx: Context, now: Long = System.currentTimeMillis()) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = Schedule.nextBoundaryAfter(now)
        val pi = PendingIntent.getBroadcast(
            ctx, 1,
            Intent(ctx, TickReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}

class TickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.sync(context)
    }
}
