package com.example.uroki6v

import java.time.DayOfWeek
import java.time.LocalTime

/** Урок в том виде, в каком он хранится и редактируется. */
data class LessonDef(
    val name: String,
    val room: String = "",
    val short: String = "",
    val note: String = "",
    val start: LocalTime,
    val end: LocalTime,
) {
    val durationMin: Int
        get() = (end.toSecondOfDay() - start.toSecondOfDay()) / 60
}

/**
 * Всё расписание: метка, уроки по дням и цвета.
 * Цвет предмета общий для всех дней (subjectColors), а для конкретного дня недели
 * можно задать свой (dayColors, ключ вида "FRIDAY|история").
 */
data class ScheduleData(
    val label: String = "",
    val days: Map<DayOfWeek, List<LessonDef>> = emptyMap(),
    val subjectColors: Map<String, Int> = emptyMap(),
    val dayColors: Map<String, Int> = emptyMap(),
) {
    fun lessonsOn(day: DayOfWeek): List<LessonDef> = days[day].orEmpty()

    /** Нет ни одного урока. */
    val isEmpty: Boolean
        get() = days.values.all { it.isEmpty() }

    private fun dayKey(day: DayOfWeek, name: String): String = day.name + "|" + SubjectColors.key(name)

    fun hasDayColor(day: DayOfWeek, name: String): Boolean = dayColors.containsKey(dayKey(day, name))

    /** Цвет предмета: сначала "только для этого дня", потом общий, потом по умолчанию. */
    fun colorOf(day: DayOfWeek, name: String): Int =
        dayColors[dayKey(day, name)] ?: subjectColors[SubjectColors.key(name)] ?: SubjectColors.base(name)

    /** Общий цвет предмета (без учёта цветов "только для дня"). */
    fun subjectColorOf(name: String): Int =
        subjectColors[SubjectColors.key(name)] ?: SubjectColors.base(name)

    fun withDay(day: DayOfWeek, list: List<LessonDef>): ScheduleData = copy(days = days + (day to list))

    /**
     * Меняет цвет урока. Если для этого дня включён собственный цвет — меняется только он,
     * иначе меняется цвет предмета и во все остальные дни тоже.
     */
    fun setColor(day: DayOfWeek, name: String, color: Int): ScheduleData =
        if (hasDayColor(day, name)) {
            copy(dayColors = dayColors + (dayKey(day, name) to color))
        } else {
            copy(subjectColors = subjectColors + (SubjectColors.key(name) to color))
        }

    /** Включает/выключает отдельный цвет предмета для этого дня недели. */
    fun setDayOnly(day: DayOfWeek, name: String, on: Boolean): ScheduleData =
        if (on) {
            copy(dayColors = dayColors + (dayKey(day, name) to colorOf(day, name)))
        } else {
            copy(dayColors = dayColors - dayKey(day, name))
        }

    /** Копирует уроки одного дня (вместе с цветами "только для дня") в другие дни, заменяя их. */
    fun copyDay(from: DayOfWeek, targets: Collection<DayOfWeek>): ScheduleData {
        val src = lessonsOn(from)
        var d = this
        for (t in targets) {
            if (t == from) continue
            var dc = d.dayColors.filterKeys { !it.startsWith(t.name + "|") }
            for (l in src) {
                if (hasDayColor(from, l.name)) dc = dc + (dayKey(t, l.name) to colorOf(from, l.name))
            }
            d = d.copy(days = d.days + (t to src), dayColors = dc)
        }
        return d
    }

    /** Цвета остальных предметов расписания — чтобы автоподбор не выбрал похожий. */
    fun usedColorsExcept(name: String): List<Int> {
        val me = SubjectColors.key(name)
        val seen = LinkedHashSet<String>()
        val out = ArrayList<Int>()
        for (dow in DayOfWeek.values()) {
            for (l in lessonsOn(dow)) {
                val k = SubjectColors.key(l.name)
                if (k.isNotEmpty() && k != me && seen.add(k)) out.add(subjectColorOf(l.name))
            }
        }
        return out
    }

    /** Подбирает цвет каждому предмету расписания (цвета "только для дня" не трогает). */
    fun autoColorsAll(): ScheduleData {
        val used = ArrayList<Int>()
        val map = LinkedHashMap<String, Int>()
        for (dow in DayOfWeek.values()) {
            for (l in lessonsOn(dow)) {
                val k = SubjectColors.key(l.name)
                if (k.isEmpty() || map.containsKey(k)) continue
                val c = SubjectColors.suggest(l.name, used)
                used.add(c)
                map[k] = c
            }
        }
        return copy(subjectColors = map)
    }

    /** Первая найденная ошибка в расписании (или null, если всё в порядке). */
    fun problem(): String? {
        for (dow in DayOfWeek.values()) {
            val list = lessonsOn(dow)
            val d = Schedule.dayShort.getValue(dow)
            for ((i, l) in list.withIndex()) {
                if (l.name.isBlank()) return "$d, урок ${i + 1}: нет названия"
                if (!l.end.isAfter(l.start)) return "$d, урок ${i + 1}: конец должен быть позже начала"
                if (i + 1 < list.size && list[i + 1].start.isBefore(l.end)) {
                    return "$d: уроки ${i + 1} и ${i + 2} пересекаются по времени"
                }
            }
        }
        return null
    }

    /** Ошибка конкретного урока — для подсказки под карточкой. */
    fun lessonProblem(day: DayOfWeek, index: Int): String? {
        val list = lessonsOn(day)
        val l = list.getOrNull(index) ?: return null
        if (!l.end.isAfter(l.start)) return "Конец должен быть позже начала"
        val next = list.getOrNull(index + 1)
        if (next != null && next.start.isBefore(l.end)) return "Пересекается со следующим уроком"
        return null
    }

    /** Приводит расписание в порядок перед сохранением: пробелы, пустые уроки, сортировка по времени, лишние цвета. */
    fun normalized(): ScheduleData {
        val cleaned = LinkedHashMap<DayOfWeek, List<LessonDef>>()
        val usedKeys = HashSet<String>()
        val usedDayKeys = HashSet<String>()
        for (dow in DayOfWeek.values()) {
            val list = lessonsOn(dow)
                .map { it.copy(name = it.name.trim(), room = it.room.trim(), short = it.short.trim(), note = it.note.trim()) }
                .filter { it.name.isNotEmpty() }
                .sortedBy { it.start }
            if (list.isEmpty()) continue
            cleaned[dow] = list
            for (l in list) {
                usedKeys.add(SubjectColors.key(l.name))
                usedDayKeys.add(dayKey(dow, l.name))
            }
        }
        return ScheduleData(
            label = label.trim().take(4),
            days = cleaned,
            subjectColors = subjectColors.filterKeys { it in usedKeys },
            dayColors = dayColors.filterKeys { it in usedDayKeys },
        )
    }

    /** Готовый вид для таймеров и виджетов: уроки по дням с уже вычисленным цветом. */
    fun toWeek(): Map<DayOfWeek, List<Lesson>> {
        val out = LinkedHashMap<DayOfWeek, List<Lesson>>()
        for (dow in DayOfWeek.values()) {
            var prevKey = ""
            var streak = 0   // какой по счёту подряд урок одного предмета: 0, 1, 2...
            val lessons = lessonsOn(dow)
                .filter { it.name.isNotBlank() && it.end.isAfter(it.start) }
                .sortedBy { it.start }
                .map { l ->
                    val k = SubjectColors.key(l.name)
                    streak = if (k == prevKey) streak + 1 else 0
                    prevKey = k
                    val baseColor = colorOf(dow, l.name)
                    Lesson(
                        name = l.name.trim(),
                        room = l.room.trim(),
                        start = l.start,
                        end = l.end,
                        short = l.short.ifBlank { l.name.trim() },
                        note = l.note.ifBlank { null },
                        color = if (streak % 2 == 1) SubjectColors.variant(baseColor) else baseColor,
                    )
                }
            if (lessons.isNotEmpty()) out[dow] = lessons
        }
        return out
    }
}

// ---------- время в минутах от полуночи ----------

fun LocalTime.toMin(): Int = hour * 60 + minute

fun minToTime(m: Int): LocalTime {
    val c = m.coerceIn(0, 1439)
    return LocalTime.of(c / 60, c % 60)
}

/** "07:05" из минут (с переходом через полночь). */
fun fmtMin(m: Int): String {
    val c = ((m % 1440) + 1440) % 1440
    return (c / 60).toString().padStart(2, '0') + ":" + (c % 60).toString().padStart(2, '0')
}

// ---------- правки списка уроков одного дня ----------

/**
 * Меняет два урока местами. Названия, кабинеты и цвета переезжают, а время остаётся
 * на своих местах — как звонки в школе: поменялся предмет, а не расписание звонков.
 */
fun List<LessonDef>.swapContent(i: Int, j: Int): List<LessonDef> {
    if (i !in indices || j !in indices || i == j) return this
    val a = this[i]
    val b = this[j]
    val m = toMutableList()
    m[i] = b.copy(start = a.start, end = a.end)
    m[j] = a.copy(start = b.start, end = b.end)
    return m
}

/** Раскладывает уроки подряд: первый начинается в startMin, у каждого длительность durMin, между ними перемена breakMin. */
fun List<LessonDef>.retimed(startMin: Int, durMin: Int, breakMin: Int): List<LessonDef> {
    var t = startMin
    return map { l ->
        val s = t.coerceIn(0, 1438)
        val e = (s + durMin).coerceIn(s + 1, 1439)
        t = s + durMin + breakMin
        l.copy(start = minToTime(s), end = minToTime(e))
    }
}

/** Заготовка нового урока после последнего: та же длительность, перемена 10 минут. */
fun List<LessonDef>.nextSlot(): LessonDef {
    val last = lastOrNull()
        ?: return LessonDef(name = "", start = LocalTime.of(8, 30), end = LocalTime.of(9, 15))
    val dur = last.durationMin.coerceAtLeast(5)
    val s = (last.end.toMin() + 10).coerceAtMost(1438)
    return LessonDef(name = "", start = minToTime(s), end = minToTime((s + dur).coerceAtMost(1439)))
}

/** Пример расписания — можно загрузить в редакторе и поправить под себя. */
object SampleSchedule {
    private fun d(
        name: String,
        room: String,
        from: String,
        to: String,
        short: String = "",
        note: String = "",
    ) = LessonDef(name, room, short, note, LocalTime.parse(from), LocalTime.parse(to))

    /** Подобранные цвета: ассоциации с предметом + чтобы соседние уроки в списке не сливались. */
    private val colors: Map<String, Int> = mapOf(
        "Классный час" to 0xFF6C6D75,
        "Труд (технология)" to 0xFF57451D,
        "Английский язык" to 0xFF540D2A,
        "Математика" to 0xFF194D8A,
        "Русский язык" to 0xFF75171E,
        "Физическая культура" to 0xFF8F4B0B,
        "История" to 0xFFA32E0D,
        "Литература" to 0xFF175E36,
        "Изобразительное искусство" to 0xFF8F7C11,
        "География" to 0xFF217D94,
        "Биология" to 0xFF0B3823,
        "Россия — мои горизонты" to 0xFF48484C,
        "Музыка" to 0xFF151B6B,
    ).entries.associate { SubjectColors.key(it.key) to it.value.toInt() }

    fun build(): ScheduleData = ScheduleData(
        label = "6В",
        subjectColors = colors,
        days = mapOf(
            DayOfWeek.MONDAY to listOf(
                d("Классный час", "110", "13:40", "14:10", note = "Разговоры о важном"),
                d("Труд (технология)", "Мастерская", "14:20", "15:00", short = "Труд"),
                d("Труд (технология)", "Мастерская", "15:10", "15:50", short = "Труд"),
                d("Английский язык", "111/4", "16:00", "16:40"),
                d("Математика", "313", "16:45", "17:25"),
                d("Русский язык", "308", "17:30", "18:10"),
            ),
            DayOfWeek.TUESDAY to listOf(
                d("Физическая культура", "Зал 2", "13:30", "14:10", short = "Физкультура"),
                d("Математика", "314", "14:25", "15:05"),
                d("История", "115", "15:20", "16:00"),
                d("Английский язык", "111/4", "16:15", "16:55"),
                d("Русский язык", "308", "17:05", "17:45"),
                d("Русский язык", "308", "17:50", "18:30"),
            ),
            DayOfWeek.WEDNESDAY to listOf(
                d("Математика", "307", "13:30", "14:10"),
                d("Литература", "308", "14:25", "15:05"),
                d("Русский язык", "308", "15:20", "16:00"),
                d("Изобразительное искусство", "101", "16:15", "16:55", short = "ИЗО"),
                d("История", "115", "17:05", "17:45"),
                d("География", "117", "17:50", "18:30"),
            ),
            DayOfWeek.THURSDAY to listOf(
                d("Биология", "316", "13:30", "14:10"),
                d("Математика", "313", "14:25", "15:05"),
                d("Литература", "308", "15:20", "16:00"),
                d("Русский язык", "308", "16:15", "16:55"),
                d("Россия — мои горизонты", "110", "17:00", "17:45", short = "Мои горизонты"),
                d("Английский язык", "111/4", "17:45", "18:25"),
            ),
            DayOfWeek.FRIDAY to listOf(
                d("Русский язык", "308", "13:30", "14:10"),
                d("Математика", "313", "14:25", "15:05"),
                d("Физическая культура", "Зал 2", "15:20", "16:00", short = "Физкультура"),
                d("Литература", "308", "16:15", "16:55"),
                d("Музыка", "221", "17:05", "17:45"),
                d("История", "115", "17:50", "18:30"),
            ),
        ),
    )
}
