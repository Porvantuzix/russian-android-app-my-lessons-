package com.example.uroki6v

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

object Notifications {
    const val CHANNEL_ID = "lessons"
    const val NOTIF_ID = 1001

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(CHANNEL_ID, "Уроки", NotificationManager.IMPORTANCE_LOW)
            ch.description = "Текущий урок и время до звонка"
            ch.setShowBadge(false)
            nm.createNotificationChannel(ch)
        }
    }

    fun build(ctx: Context, now: Long): Notification {
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_lesson)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open)

        when (val st = Schedule.stateAt(now)) {
            is LessonState.Active -> {
                val total = ((st.endMs - st.startMs) / 1000L).toInt().coerceAtLeast(1)
                val done = ((now - st.startMs) / 1000L).toInt().coerceIn(0, total)
                b.setContentTitle(listOf(st.lesson.name, st.lesson.roomLabel).filter { it.isNotBlank() }.joinToString(" · "))
                    .setContentText("Урок ${st.number} из ${st.total}, звонок в ${st.lesson.end}")
                    .setWhen(st.endMs)
                    .setProgress(total, done, false)
            }

            is LessonState.Break -> {
                val total = ((st.endMs - st.startMs) / 1000L).toInt().coerceAtLeast(1)
                val done = ((now - st.startMs) / 1000L).toInt().coerceIn(0, total)
                b.setContentTitle("Перемена · далее ${st.next.name}")
                    .setContentText(listOf(st.next.roomLabel, "начало в ${st.next.start}").filter { it.isNotBlank() }.joinToString(", "))
                    .setWhen(st.endMs)
                    .setProgress(total, done, false)
            }

            is LessonState.Waiting -> {
                b.setContentTitle("Скоро уроки · ${st.next.name}")
                    .setContentText(listOf(st.next.roomLabel, "начало в ${st.next.start}").filter { it.isNotBlank() }.joinToString(", "))
                    .setWhen(st.startMs)
            }

            is LessonState.Empty -> {
                b.setContentTitle("Мои уроки")
                    .setContentText("Расписание не настроено")
            }
        }
        return b.build()
    }
}
