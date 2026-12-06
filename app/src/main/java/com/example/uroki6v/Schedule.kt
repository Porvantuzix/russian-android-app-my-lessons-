package com.example.uroki6v

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Один урок. short — короткое название для виджета, color — основной цвет предмета. */
data class Lesson(
    val name: String,
    val room: String,
    val start: LocalTime,
    val end: LocalTime,
    val short: String = name,
    val note: String? = null,
    val color: Int = 0xFF3C3C42.toInt(),
) {
    /** "каб. 313", "каб. 111/4", а для "Мастерская" / "Зал 2" — как есть. Если кабинета нет — пусто. */
    val roomLabel: String
        get() = when {
            room.isBlank() -> ""
            room.first().isDigit() -> "каб. $room"
            else -> room
        }
}

sealed interface LessonState {
    /** Идёт урок. */
    data class Active(
        val lesson: Lesson,
        val number: Int,
        val total: Int,
        val startMs: Long,
        val endMs: Long,
    ) : LessonState

    /** Перемена между уроками. next — следующий урок. */
    data class Break(
        val next: Lesson,
        val number: Int,
        val total: Int,
        val startMs: Long,
        val endMs: Long,
    ) : LessonState

    /** Уроков сейчас нет: до начала дня, после уроков или выходной. */
    data class Waiting(
        val next: Lesson,
        val dayOffset: Int,
        val date: LocalDate,
        val startMs: Long,
    ) : LessonState

    /** Расписание не настроено: во всей неделе нет ни одного урока. */
    object Empty : LessonState
}

object Schedule {
    const val CONFETTI_MS = 5_000L
    private const val EARLY_MIN = 15L

    /** Расписание целиком (то, что редактируется) и его готовый вид для таймеров. */
    private class Snapshot(
        val data: ScheduleData,
        val week: Map<DayOfWeek, List<Lesson>>,
    )

    @Volatile
    private var snap = Snapshot(ScheduleData(), emptyMap())

    /** Меняется при загрузке из памяти и при сохранении из редактора. */
    fun set(data: ScheduleData) {
        snap = Snapshot(data, data.toWeek())
    }

    val data: ScheduleData
        get() = snap.data

    val week: Map<DayOfWeek, List<Lesson>>
        get() = snap.week

    /** Есть ли в неделе хотя бы один урок. */
    val isConfigured: Boolean
        get() = snap.week.values.any { it.isNotEmpty() }

    /** Дни недели, в которые есть уроки, по порядку (Пн, Вт, ...). */
    val schoolDays: List<DayOfWeek>
        get() = DayOfWeek.values().filter { !snap.week[it].isNullOrEmpty() }

    val dayFull = mapOf(
        DayOfWeek.MONDAY to "Понедельник",
        DayOfWeek.TUESDAY to "Вторник",
        DayOfWeek.WEDNESDAY to "Среда",
        DayOfWeek.THURSDAY to "Четверг",
        DayOfWeek.FRIDAY to "Пятница",
        DayOfWeek.SATURDAY to "Суббота",
        DayOfWeek.SUNDAY to "Воскресенье",
    )

    val dayShort = mapOf(
        DayOfWeek.MONDAY to "Пн",
        DayOfWeek.TUESDAY to "Вт",
        DayOfWeek.WEDNESDAY to "Ср",
        DayOfWeek.THURSDAY to "Чт",
        DayOfWeek.FRIDAY to "Пт",
        DayOfWeek.SATURDAY to "Сб",
        DayOfWeek.SUNDAY to "Вс",
    )

    val monthsGen = arrayOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря",
    )

    fun lessonsOn(date: LocalDate): List<Lesson> = week[date.dayOfWeek].orEmpty()

    private fun ms(date: LocalDate, time: LocalTime, zone: ZoneId): Long =
        date.atTime(time).atZone(zone).toInstant().toEpochMilli()

    private fun dateOf(nowMs: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()

    /** Что происходит прямо сейчас. */
    fun stateAt(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): LessonState {
        val today = dateOf(nowMs, zone)
        val todays = lessonsOn(today)
        var prevEnd: Long? = null
        for ((i, lesson) in todays.withIndex()) {
            val s = ms(today, lesson.start, zone)
            val e = ms(today, lesson.end, zone)
            if (nowMs < s) {
                val pe = prevEnd
                return if (pe == null) {
                    LessonState.Waiting(lesson, 0, today, s)
                } else {
                    LessonState.Break(lesson, i + 1, todays.size, pe, s)
                }
            }
            if (nowMs < e) {
                return LessonState.Active(lesson, i + 1, todays.size, s, e)
            }
            prevEnd = e
        }
        for (d in 1..7) {
            val date = today.plusDays(d.toLong())
            val ls = lessonsOn(date)
            if (ls.isNotEmpty()) {
                return LessonState.Waiting(ls.first(), d, date, ms(date, ls.first().start, zone))
            }
        }
        return LessonState.Empty
    }

    /** Сколько мс прошло с конца последнего закончившегося урока (сегодня). */
    fun msSinceLessonEnd(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val today = dateOf(nowMs, zone)
        var best = Long.MAX_VALUE
        for (le in lessonsOn(today)) {
            val e = ms(today, le.end, zone)
            if (e <= nowMs) best = minOf(best, nowMs - e)
        }
        return best
    }

    /** Время "в школе": за 15 минут до первого урока и до конца последнего. */
    fun isSchoolWindow(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val today = dateOf(nowMs, zone)
        val ls = lessonsOn(today)
        if (ls.isEmpty()) return false
        val from = ms(today, ls.first().start, zone) - EARLY_MIN * 60_000L
        val to = ms(today, ls.last().end, zone) + CONFETTI_MS + 500L
        return nowMs in from..to
    }

    /** Ближайший момент, когда нужно пересчитать виджет (начало/конец урока и т.д.). */
    fun nextBoundaryAfter(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val today = dateOf(nowMs, zone)
        var best = Long.MAX_VALUE
        fun consider(t: Long) {
            if (t > nowMs + 500L && t < best) best = t
        }
        for (d in 0..1) {
            val date = today.plusDays(d.toLong())
            val ls = lessonsOn(date)
            if (ls.isNotEmpty()) consider(ms(date, ls.first().start, zone) - EARLY_MIN * 60_000L)
            for (le in ls) {
                consider(ms(date, le.start, zone))
                consider(ms(date, le.end, zone))
                consider(ms(date, le.end, zone) + CONFETTI_MS + 1_000L)
            }
        }
        consider(ms(today.plusDays(1), LocalTime.of(0, 1), zone))
        return best
    }
}

// ---------- Форматирование времени ----------

fun formatClock(totalSec: Long): String {
    val s = totalSec.coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    val mm = m.toString().padStart(2, '0')
    val ss = sec.toString().padStart(2, '0')
    return if (h > 0) "$h:$mm:$ss" else "$mm:$ss"
}

/** Сколько прошло (округляем вниз). */
fun elapsedText(ms: Long): String = formatClock(ms / 1000)

/** Сколько осталось (округляем вверх). */
fun remainingText(ms: Long): String = formatClock((ms.coerceAtLeast(0L) + 999L) / 1000)
