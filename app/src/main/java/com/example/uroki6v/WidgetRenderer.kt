package com.example.uroki6v

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews

/** Рисует виджеты. Вызывается сервисом (часто) и системой/будильником (редко). */
object WidgetRenderer {

    private val WHITE = 0xFFFFFFFF.toInt()
    private val GRAY = 0xFFA4A4AA.toInt()

    /** Обновляет оба виджета: полоску 4×1 и второй (урок + следующие уроки). */
    fun updateAll(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
        val mgr = AppWidgetManager.getInstance(ctx)
        for (id in mgr.getAppWidgetIds(ComponentName(ctx, LessonWidget::class.java))) {
            try {
                mgr.updateAppWidget(id, buildStrip(ctx, mgr.getAppWidgetOptions(id), nowMs))
            } catch (e: Exception) {
                // если лаунчер не принял обновление — не страшно, будет следующее
            }
        }
        for (id in mgr.getAppWidgetIds(ComponentName(ctx, ScheduleWidget::class.java))) {
            try {
                mgr.updateAppWidget(id, ScheduleRenderer.build(ctx, mgr.getAppWidgetOptions(id), nowMs))
            } catch (e: Exception) {
            }
        }
    }

    /** Нажатие на виджет открывает приложение. */
    internal fun openAppIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Текущий размер виджета в dp (ширина, высота) с учётом ориентации экрана. */
    internal fun sizeDp(ctx: Context, opts: Bundle, defW: Int, defH: Int): Pair<Int, Int> {
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val maxW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val minH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        val w = (if (land) maxW else minW).takeIf { it > 0 } ?: defW
        val h = (if (land) minH else maxH).takeIf { it > 0 } ?: defH
        return w to h
    }

    /** Кадр конфетти для виджета. since — мс с конца урока. */
    internal fun confettiBitmap(wDp: Int, hDp: Int, since: Long): Bitmap {
        val wPx = (wDp * 2).coerceIn(60, 700)
        val hPx = (hDp * 2).coerceIn(60, 360)
        val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        Confetti.draw(
            Canvas(bmp), wPx.toFloat(), hPx.toFloat(),
            since / 1000f, Schedule.CONFETTI_MS / 1000f,
            unit = 2f, fall = 0.12f, spawn = 2.6f, count = 48,
        )
        return bmp
    }

    // ------------------------------------------------------------------
    //  Виджет 1: полоска 4×1
    // ------------------------------------------------------------------
    private fun buildStrip(ctx: Context, opts: Bundle, now: Long): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_lesson)
        val d = ctx.resources.displayMetrics.density
        val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 250
        val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0).takeIf { it > 0 } ?: 70

        rv.setOnClickPendingIntent(R.id.widget_root, openAppIntent(ctx))

        // 1) Урок только что закончился — конфетти
        val since = Schedule.msSinceLessonEnd(now)
        if (since < Schedule.CONFETTI_MS) {
            show(rv, normal = false, confetti = true)
            rv.setImageViewBitmap(R.id.confetti_img, confettiBitmap(wDp, hDp, since))
            rv.setTextViewText(R.id.confetti_text, "Урок окончен!")
            return rv
        }

        when (val st = Schedule.stateAt(now)) {
            is LessonState.Active -> {
                val remaining = st.endMs - now
                val total = (st.endMs - st.startMs).coerceAtLeast(1L)
                val elapsed = (now - st.startMs).coerceIn(0L, total)
                show(rv, normal = true, confetti = false)
                setBar(rv, d, wDp, elapsed.toFloat() / total)
                val rt = SystemClock.elapsedRealtime()
                // слева: сколько идёт урок (тикает само)
                rv.setViewVisibility(R.id.txt_left, View.GONE)
                rv.setViewVisibility(R.id.chrono_up, View.VISIBLE)
                rv.setChronometerCountDown(R.id.chrono_up, false)
                rv.setChronometer(R.id.chrono_up, rt - elapsed, null, true)
                // справа: сколько осталось (тикает само)
                rv.setViewVisibility(R.id.txt_right, View.GONE)
                rv.setViewVisibility(R.id.chrono_down, View.VISIBLE)
                rv.setChronometerCountDown(R.id.chrono_down, true)
                rv.setChronometer(R.id.chrono_down, rt + remaining, "−%s", true)
                lessonRow(rv, st.lesson, WHITE)
            }

            is LessonState.Break -> {
                val total = (st.endMs - st.startMs).coerceAtLeast(1L)
                val elapsed = (now - st.startMs).coerceIn(0L, total)
                show(rv, normal = true, confetti = false)
                setBar(rv, d, wDp, elapsed.toFloat() / total)
                rv.setViewVisibility(R.id.chrono_up, View.GONE)
                rv.setViewVisibility(R.id.txt_left, View.VISIBLE)
                rv.setTextViewText(R.id.txt_left, "Перемена · далее")
                rv.setViewVisibility(R.id.txt_right, View.GONE)
                rv.setViewVisibility(R.id.chrono_down, View.VISIBLE)
                rv.setChronometerCountDown(R.id.chrono_down, true)
                rv.setChronometer(R.id.chrono_down, SystemClock.elapsedRealtime() + (st.endMs - now), "−%s", true)
                lessonRow(rv, st.next, GRAY)
            }

            is LessonState.Waiting -> {
                show(rv, normal = true, confetti = false)
                rv.setViewVisibility(R.id.bar, View.INVISIBLE)
                rv.setViewVisibility(R.id.chrono_up, View.GONE)
                rv.setViewVisibility(R.id.txt_left, View.VISIBLE)
                val at = st.next.start.toString()
                rv.setTextViewText(
                    R.id.txt_left,
                    when (st.dayOffset) {
                        0 -> "Начало в $at"
                        1 -> "Завтра в $at"
                        else -> "${Schedule.dayShort.getValue(st.date.dayOfWeek)} в $at"
                    },
                )
                rv.setViewVisibility(R.id.txt_right, View.GONE)
                if (st.dayOffset == 0) {
                    rv.setViewVisibility(R.id.chrono_down, View.VISIBLE)
                    rv.setChronometerCountDown(R.id.chrono_down, true)
                    rv.setChronometer(R.id.chrono_down, SystemClock.elapsedRealtime() + (st.startMs - now), "−%s", true)
                } else {
                    rv.setViewVisibility(R.id.chrono_down, View.GONE)
                }
                lessonRow(rv, st.next, GRAY)
            }

            is LessonState.Empty -> {
                // расписание ещё не настроено
                show(rv, normal = true, confetti = false)
                rv.setViewVisibility(R.id.bar, View.INVISIBLE)
                rv.setViewVisibility(R.id.chrono_up, View.GONE)
                rv.setViewVisibility(R.id.chrono_down, View.GONE)
                rv.setViewVisibility(R.id.txt_right, View.GONE)
                rv.setViewVisibility(R.id.txt_left, View.VISIBLE)
                rv.setTextViewText(R.id.txt_left, "Пока ничего не настроено")
                rv.setTextViewText(R.id.lesson_name, "Нажми, чтобы настроить")
                rv.setTextColor(R.id.lesson_name, GRAY)
                rv.setViewVisibility(R.id.room_pill, View.GONE)
            }
        }
        return rv
    }

    private fun lessonRow(rv: RemoteViews, lesson: Lesson, nameColor: Int) {
        rv.setTextViewText(R.id.lesson_name, lesson.short)
        rv.setTextColor(R.id.lesson_name, nameColor)
        rv.setTextViewText(R.id.room_pill, lesson.roomLabel)
        rv.setViewVisibility(R.id.room_pill, if (lesson.roomLabel.isBlank()) View.GONE else View.VISIBLE)
    }

    private fun setBar(rv: RemoteViews, d: Float, wDp: Int, fraction: Float) {
        val barDp = (wDp - 32 - 104).coerceAtLeast(60)
        val bmp = PlayerBar.render((barDp * d).toInt(), (12 * d).toInt(), fraction)
        rv.setViewVisibility(R.id.bar, View.VISIBLE)
        rv.setImageViewBitmap(R.id.bar, bmp)
    }

    private fun show(rv: RemoteViews, normal: Boolean, confetti: Boolean) {
        rv.setViewVisibility(R.id.normal_box, if (normal) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.confetti_img, if (confetti) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.confetti_text, if (confetti) View.VISIBLE else View.GONE)
    }
}
