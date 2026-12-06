package com.example.uroki6v

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.content.ContextCompat

/**
 * Живёт только в школьное время: держит уведомление и обновляет виджеты
 * (раз в 5 секунд, а когда идёт конфетти после звонка — 5 раз в секунду).
 */
class LessonService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastNotifAt = 0L
    private var lastNotifKey = ""

    private val ticker = object : Runnable {
        override fun run() {
            tick()
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.removeCallbacks(ticker)
            handler.post(ticker)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannel(this)
        ContextCompat.registerReceiver(
            this, screenReceiver, IntentFilter(Intent.ACTION_SCREEN_ON),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val now = System.currentTimeMillis()
        val n = Notifications.build(this, now)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(Notifications.NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(Notifications.NOTIF_ID, n)
        }
        lastNotifAt = now
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        try {
            unregisterReceiver(screenReceiver)
        } catch (e: Exception) {
        }
        super.onDestroy()
    }

    private fun tick() {
        val now = System.currentTimeMillis()

        // Вне школьного времени (или уведомление выключено) — сервис больше не нужен
        if (!Prefs.notifyEnabled(this) || !Schedule.isSchoolWindow(now)) {
            WidgetRenderer.updateAll(this, now)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            Scheduler.scheduleNext(this, now)
            return
        }

        WidgetRenderer.updateAll(this, now)

        val st = Schedule.stateAt(now)
        val key = when (st) {
            is LessonState.Active -> "A${st.startMs}"
            is LessonState.Break -> "B${st.startMs}"
            is LessonState.Waiting -> "W${st.startMs}"
            is LessonState.Empty -> "E"
        }
        if (key != lastNotifKey || now - lastNotifAt >= 15_000L) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(Notifications.NOTIF_ID, Notifications.build(this, now))
            lastNotifKey = key
            lastNotifAt = now
        }

        handler.postDelayed(ticker, delayFor(st, now))
    }

    private fun delayFor(st: LessonState, now: Long): Long {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val boundary = when (st) {
            is LessonState.Active -> st.endMs - now
            is LessonState.Break -> st.endMs - now
            is LessonState.Waiting -> st.startMs - now
            is LessonState.Empty -> 60_000L
        }
        val since = Schedule.msSinceLessonEnd(now)

        var d: Long = when {
            !pm.isInteractive -> 15_000L            // экран выключен — не тратим батарею
            since < Schedule.CONFETTI_MS -> 200L    // конфетти
            else -> 5_000L                          // таймеры тикают сами, нужно только двигать полоску
        }
        // просыпаемся точно в важные моменты (конец урока / начало следующего)
        d = minOf(d, boundary + 5L)
        return d.coerceAtLeast(50L)
    }
}
