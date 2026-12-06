package com.example.uroki6v

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.Instant
import java.time.ZoneId

/**
 * Виджет 2: слева таймер до конца урока, название и кабинет,
 * справа — следующие три урока (цветные, как в приложении).
 * Размер: от 2×2 до 3×4 клеток (см. res/xml/schedule_widget_info.xml).
 */
class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Scheduler.sync(context)
    }

    override fun onEnabled(context: Context) {
        Scheduler.sync(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        WidgetRenderer.updateAll(context)
    }
}

object ScheduleRenderer {

    private const val PAD_H = 12
    private const val DIVIDER_W = 17      // разделитель 1dp + по 8dp отступа (только в широкой раскладке)
    private const val NARROW_INFO_H = 100 // сколько места занимает верхний блок в узкой раскладке

    private val WHITE = 0xFFFFFFFF.toInt()
    private val GRAY = 0xFFA4A4AA.toInt()

    /** Левая часть: таймер (или крупный текст, когда таймера нет), название, кабинет. */
    private class Left(
        val label: String,
        val timerMs: Long?,
        val big: String?,
        val name: String,
        val nameCompact: String,
        val room: String?,
        val fraction: Float?,
    )

    /** Всё, что показывает виджет в данный момент. */
    private class Model(
        val left: Left,
        val title: String,
        val lessons: List<Lesson>,
        val forceTitle: Boolean,
        val emptyText: String = "Больше уроков нет",
    )

    fun build(ctx: Context, opts: Bundle, now: Long): RemoteViews {
        val d = ctx.resources.displayMetrics.density
        val (wDp, hDp) = WidgetRenderer.sizeDp(ctx, opts, 250, 110)
        val narrow = wDp < 150   // 2 клетки в ширину — раскладка в столбик
        val roomy = hDp >= 150   // 3 клетки в высоту — можно показать больше

        val rv = RemoteViews(
            ctx.packageName,
            if (narrow) R.layout.widget_schedule_narrow else R.layout.widget_schedule_wide,
        )
        rv.setOnClickPendingIntent(R.id.s_root, WidgetRenderer.openAppIntent(ctx))

        // Урок только что закончился — конфетти на весь виджет
        val since = Schedule.msSinceLessonEnd(now)
        if (since < Schedule.CONFETTI_MS) {
            rv.setViewVisibility(R.id.s_main, View.GONE)
            rv.setViewVisibility(R.id.s_confetti, View.VISIBLE)
            rv.setViewVisibility(R.id.s_confetti_text, View.VISIBLE)
            rv.setImageViewBitmap(R.id.s_confetti, WidgetRenderer.confettiBitmap(wDp, hDp, since))
            rv.setTextViewText(R.id.s_confetti_text, "Урок окончен!")
            rv.setTextViewTextSize(R.id.s_confetti_text, TypedValue.COMPLEX_UNIT_SP, if (narrow) 15f else 19f)
            return rv
        }
        rv.setViewVisibility(R.id.s_main, View.VISIBLE)
        rv.setViewVisibility(R.id.s_confetti, View.GONE)
        rv.setViewVisibility(R.id.s_confetti_text, View.GONE)

        val model = modelAt(now)
        val left = model.left

        val padV = if (roomy) 12 else 10
        rv.setViewPadding(R.id.s_main, (PAD_H * d).toInt(), (padV * d).toInt(), (PAD_H * d).toInt(), (padV * d).toInt())

        val inner = wDp - 2 * PAD_H - (if (narrow) 0 else DIVIDER_W)
        val leftW = if (narrow) inner else inner * 4 / 9
        val rightW = if (narrow) inner else inner * 5 / 9

        // ---------- левая часть ----------
        rv.setTextViewText(R.id.s_label, left.label)

        val timer = left.timerMs
        if (timer != null) {
            val rem = timer.coerceAtLeast(0L)
            val chars = if (rem >= 3_600_000L) 7 else 5       // "24:36" или "1:24:36"
            val cap = if (narrow) 28f else if (roomy) 36f else 30f
            val sp = minOf(cap, leftW / (0.6f * chars)).coerceAtLeast(14f)
            rv.setViewVisibility(R.id.s_big, View.GONE)
            rv.setViewVisibility(R.id.s_time, View.VISIBLE)
            rv.setTextViewTextSize(R.id.s_time, TypedValue.COMPLEX_UNIT_SP, sp)
            rv.setChronometerCountDown(R.id.s_time, true)
            rv.setChronometer(R.id.s_time, SystemClock.elapsedRealtime() + rem, null, true)
        } else {
            rv.setViewVisibility(R.id.s_time, View.GONE)
            rv.setViewVisibility(R.id.s_big, View.VISIBLE)
            rv.setTextViewText(R.id.s_big, left.big ?: "")
            rv.setTextViewTextSize(R.id.s_big, TypedValue.COMPLEX_UNIT_SP, if (narrow) 17f else 21f)
        }

        val frac = left.fraction
        if (frac != null && roomy && !narrow) {
            rv.setViewVisibility(R.id.s_bar, View.VISIBLE)
            rv.setImageViewBitmap(R.id.s_bar, ThinBar.render((leftW * d).toInt(), (4 * d).toInt(), frac))
        } else {
            rv.setViewVisibility(R.id.s_bar, View.GONE)
        }

        // название: в низком виджете одна строка (s_name), в высоком — до двух (s_name2)
        val nameId = if (roomy) R.id.s_name2 else R.id.s_name
        rv.setViewVisibility(if (roomy) R.id.s_name else R.id.s_name2, View.GONE)
        rv.setViewVisibility(nameId, View.VISIBLE)
        rv.setTextViewText(nameId, if (roomy) left.name else left.nameCompact)
        rv.setTextColor(nameId, if (timer != null) WHITE else GRAY)
        rv.setTextViewTextSize(
            nameId, TypedValue.COMPLEX_UNIT_SP,
            if (!roomy) 12.5f else if (narrow) 13f else 15f,
        )

        val room = left.room
        if (room != null) {
            rv.setViewVisibility(R.id.s_room, View.VISIBLE)
            rv.setTextViewText(R.id.s_room, room)
            rv.setTextViewTextSize(R.id.s_room, TypedValue.COMPLEX_UNIT_SP, if (roomy) 12f else 11f)
        } else {
            rv.setViewVisibility(R.id.s_room, View.GONE)
        }

        // ---------- правая часть: следующие уроки ----------
        val lessons = model.lessons
        val rowRoomy = roomy && !narrow
        val showTitle = rowRoomy || model.forceTitle
        val usableH = hDp - 2 * padV - 2
        val availH = if (narrow) usableH - NARROW_INFO_H else usableH
        val n = capacity(lessons.size, availH, showTitle, if (rowRoomy) 36 else 23)

        val showRight = if (narrow) roomy && (n > 0 || lessons.isEmpty()) else true
        if (!showRight) {
            rv.setViewVisibility(R.id.s_right, View.GONE)
            return rv
        }
        rv.setViewVisibility(R.id.s_right, View.VISIBLE)

        rv.setViewVisibility(R.id.s_rtitle, if (showTitle) View.VISIBLE else View.GONE)
        rv.setTextViewText(R.id.s_rtitle, model.title)

        val rowIds = intArrayOf(R.id.s_row1, R.id.s_row2, R.id.s_row3)
        val nameIds = intArrayOf(R.id.s_row1_name, R.id.s_row2_name, R.id.s_row3_name)
        val subIds = intArrayOf(R.id.s_row1_sub, R.id.s_row2_sub, R.id.s_row3_sub)
        val roomIds = intArrayOf(R.id.s_row1_room, R.id.s_row2_room, R.id.s_row3_room)
        val bgIds = intArrayOf(R.id.s_row1_bg, R.id.s_row2_bg, R.id.s_row3_bg)
        val boxIds = intArrayOf(R.id.s_row1_box, R.id.s_row2_box, R.id.s_row3_box)
        val bgW = (rightW.coerceAtLeast(60) * d).toInt()
        val bgH = ((if (rowRoomy) 36 else 22) * d).toInt()
        val padStart = (9 * d).toInt()
        val padEnd = (8 * d).toInt()
        val padRowV = ((if (rowRoomy) 4 else 3) * d).toInt()

        for (i in 0 until 3) {
            if (i >= n) {
                rv.setViewVisibility(rowIds[i], View.GONE)
                continue
            }
            val l = lessons[i]
            rv.setViewVisibility(rowIds[i], View.VISIBLE)
            rv.setImageViewBitmap(bgIds[i], RowBg.get(l.color, bgW, bgH, 11f * d))
            rv.setViewPadding(boxIds[i], padStart, padRowV, padEnd, padRowV)
            rv.setTextViewText(nameIds[i], l.short)
            rv.setTextViewTextSize(nameIds[i], TypedValue.COMPLEX_UNIT_SP, if (rowRoomy) 13f else 12f)
            if (rowRoomy) {
                rv.setViewVisibility(subIds[i], View.VISIBLE)
                rv.setTextViewText(
                    subIds[i],
                    if (l.room.isBlank()) {
                        l.start.toString()
                    } else if (rightW >= 105) {
                        "${l.start} · ${l.roomLabel}"
                    } else {
                        "${l.start} · ${l.room}"
                    },
                )
                rv.setViewVisibility(roomIds[i], View.GONE)
            } else {
                rv.setViewVisibility(subIds[i], View.GONE)
                val showRoom = rightW >= 112 && l.room.isNotBlank() && l.room.length <= 6   // "Мастерская" в строку не влезет
                rv.setViewVisibility(roomIds[i], if (showRoom) View.VISIBLE else View.GONE)
                if (showRoom) rv.setTextViewText(roomIds[i], l.room)
            }
        }

        rv.setViewVisibility(R.id.s_empty, if (lessons.isEmpty()) View.VISIBLE else View.GONE)
        rv.setTextViewText(R.id.s_empty, model.emptyText)

        val rest = lessons.size - n
        if (rest > 0) {
            rv.setViewVisibility(R.id.s_more, View.VISIBLE)
            rv.setTextViewText(R.id.s_more, moreText(rest))
        } else {
            rv.setViewVisibility(R.id.s_more, View.GONE)
        }
        return rv
    }

    /** Что показать сейчас: состояние урока → левая часть и список справа. */
    private fun modelAt(now: Long): Model {
        val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        val todays = Schedule.lessonsOn(today)

        return when (val st = Schedule.stateAt(now)) {
            is LessonState.Active -> {
                val total = (st.endMs - st.startMs).coerceAtLeast(1L)
                val elapsed = (now - st.startMs).coerceIn(0L, total)
                Model(
                    left = Left(
                        label = "УРОК ${st.number} ИЗ ${st.total}",
                        timerMs = st.endMs - now,
                        big = null,
                        name = st.lesson.short,
                        nameCompact = st.lesson.short,
                        room = st.lesson.roomLabel,
                        fraction = elapsed.toFloat() / total,
                    ),
                    title = "ДАЛЬШЕ",
                    lessons = todays.drop(st.number),
                    forceTitle = false,
                )
            }

            is LessonState.Break -> {
                val total = (st.endMs - st.startMs).coerceAtLeast(1L)
                val elapsed = (now - st.startMs).coerceIn(0L, total)
                Model(
                    left = Left(
                        label = "ПЕРЕМЕНА",
                        timerMs = st.endMs - now,
                        big = null,
                        name = "Далее: ${st.next.short}",
                        nameCompact = "→ ${st.next.short}",
                        room = st.next.roomLabel,
                        fraction = elapsed.toFloat() / total,
                    ),
                    title = "ДАЛЬШЕ",
                    lessons = todays.drop(st.number),
                    forceTitle = false,
                )
            }

            is LessonState.Empty -> Model(
                left = Left(
                    label = "МОИ УРОКИ",
                    timerMs = null,
                    big = "Не настроено",
                    name = "Нажми, чтобы настроить",
                    nameCompact = "Нажми и настрой",
                    room = null,
                    fraction = null,
                ),
                title = "РАСПИСАНИЕ",
                lessons = emptyList(),
                forceTitle = false,
                emptyText = "Добавь уроки в приложении",
            )

            is LessonState.Waiting -> {
                if (st.dayOffset == 0) {
                    // до начала первого урока сегодня
                    Model(
                        left = Left(
                            label = "ДО УРОКОВ",
                            timerMs = st.startMs - now,
                            big = null,
                            name = "Первый: ${st.next.short}",
                            nameCompact = "→ ${st.next.short}",
                            room = st.next.roomLabel,
                            fraction = null,
                        ),
                        title = "ДАЛЬШЕ",
                        lessons = todays.drop(1),
                        forceTitle = false,
                    )
                } else {
                    // уроки кончились (или выходной): показываем, что будет дальше
                    val finishedToday = todays.isNotEmpty()
                    val dayLabel = if (st.dayOffset == 1) "Завтра" else Schedule.dayFull.getValue(st.date.dayOfWeek)
                    val bye = if (finishedToday) "Хорошего вечера" else "Отдыхай"
                    Model(
                        left = Left(
                            label = if (finishedToday) "УРОКИ ОКОНЧЕНЫ" else "СЕГОДНЯ БЕЗ УРОКОВ",
                            timerMs = null,
                            big = if (finishedToday) "На сегодня всё" else "Выходной",
                            name = bye,
                            nameCompact = bye,
                            room = null,
                            fraction = null,
                        ),
                        title = "${dayLabel.uppercase()} · ${st.next.start}",
                        lessons = Schedule.lessonsOn(st.date),
                        forceTitle = true,
                    )
                }
            }
        }
    }

    /** Сколько строк (до 3) влезет по высоте вместе с подписью "осталось ещё…". */
    private fun capacity(count: Int, availH: Int, showTitle: Boolean, rowH: Int): Int {
        val header = if (showTitle) 16 else 0
        var n = minOf(3, count)
        while (n > 0) {
            val rows = n * rowH + (n - 1) * 3
            val footer = if (count > n) 17 else 0
            if (header + rows + footer <= availH) return n
            n--
        }
        return 0
    }

    private fun moreText(n: Int): String {
        val m10 = n % 10
        val m100 = n % 100
        return when {
            m10 == 1 && m100 != 11 -> "остался ещё $n урок"
            m10 in 2..4 && m100 !in 12..14 -> "осталось ещё $n урока"
            else -> "осталось ещё $n уроков"
        }
    }
}
