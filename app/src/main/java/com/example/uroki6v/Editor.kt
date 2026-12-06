package com.example.uroki6v

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek

private val Danger = Color(0xFFFF6B60)

/** index = -1 — новый урок. */
private class LessonEdit(val index: Int, val def: LessonDef)

private class Confirm(val title: String, val text: String, val yes: String, val onYes: () -> Unit)

// =====================================================================
//  Редактор расписания
// =====================================================================
@Composable
fun EditorScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val initial = remember { Schedule.data }
    var draft by remember { mutableStateOf(initial) }
    var day by remember {
        mutableStateOf(DayOfWeek.values().firstOrNull { initial.lessonsOn(it).isNotEmpty() } ?: DayOfWeek.MONDAY)
    }
    var edit by remember { mutableStateOf<LessonEdit?>(null) }
    var colorIdx by remember { mutableStateOf<Int?>(null) }
    var showAutoTime by remember { mutableStateOf(false) }
    var showCopy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    val dirty = draft != initial
    val problem = draft.problem()
    val lessons = draft.lessonsOn(day)
    val dayName = Schedule.dayShort.getValue(day)
    val bars = WindowInsets.systemBars.asPaddingValues()

    fun leave() {
        if (dirty) {
            confirm = Confirm("Выйти без сохранения?", "Все изменения пропадут.", "Выйти") { onClose() }
        } else {
            onClose()
        }
    }

    fun save() {
        ScheduleStore.save(ctx, draft.normalized())
        Scheduler.sync(ctx)
        onClose()
    }

    BackHandler { leave() }

    Column(Modifier.fillMaxSize().background(Bg).imePadding()) {
        EditorTopBar(
            topPad = bars.calculateTopPadding(),
            canSave = problem == null,
            onBack = { leave() },
            onSave = { save() },
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 4.dp,
                bottom = bars.calculateBottomPadding() + 32.dp,
            ),
        ) {
            if (problem != null) {
                item { ProblemBanner(problem) }
            }
            item {
                EditField(
                    "Метка слева вверху (класс или имя, до 4 символов)",
                    draft.label,
                    { draft = draft.copy(label = it.take(4)) },
                    "6В",
                )
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (dow in DayOfWeek.values()) {
                        DayChip(
                            label = Schedule.dayShort.getValue(dow),
                            selected = dow == day,
                            isToday = draft.lessonsOn(dow).isNotEmpty(),
                            modifier = Modifier.weight(1f),
                            onClick = { day = dow },
                        )
                    }
                }
                Txt(
                    "Обводка у дня — в нём есть уроки. Цвет предмета общий для всех дней. " +
                        "Кнопка «$dayName» справа от урока — отдельный цвет только для этого дня, " +
                        "✦ — подобрать цвет автоматически. Нажми на кружок, чтобы выбрать цвет самому.",
                    12.sp, Muted,
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToolButton("Автовремя", { showAutoTime = true }, Modifier.weight(1f))
                    ToolButton("Копировать", { showCopy = true }, Modifier.weight(1f))
                    ToolButton(
                        "Очистить",
                        {
                            confirm = Confirm(
                                "Очистить день?",
                                "Все уроки в этом дне будут удалены.",
                                "Очистить",
                            ) { draft = draft.withDay(day, emptyList()) }
                        },
                        Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(14.dp))
            }
            if (lessons.isEmpty()) {
                item {
                    Txt(
                        "В этот день уроков нет — это выходной. Добавь урок или скопируй другой день.",
                        14.sp, Muted, modifier = Modifier.padding(bottom = 14.dp),
                    )
                }
            }
            itemsIndexed(lessons) { i, def ->
                EditorLessonCard(
                    index = i,
                    count = lessons.size,
                    def = def,
                    color = draft.colorOf(day, def.name),
                    perDay = draft.hasDayColor(day, def.name),
                    dayLabel = dayName,
                    problem = draft.lessonProblem(day, i),
                    onUp = { draft = draft.withDay(day, lessons.swapContent(i, i - 1)) },
                    onDown = { draft = draft.withDay(day, lessons.swapContent(i, i + 1)) },
                    onEdit = { edit = LessonEdit(i, def) },
                    onColor = { colorIdx = i },
                    onPerDay = { draft = draft.setDayOnly(day, def.name, !draft.hasDayColor(day, def.name)) },
                    onAuto = {
                        draft = draft.setColor(
                            day, def.name,
                            SubjectColors.suggest(def.name, draft.usedColorsExcept(def.name)),
                        )
                    },
                )
            }
            item {
                GhostButton(
                    "＋  Добавить урок",
                    { edit = LessonEdit(-1, lessons.nextSlot()) },
                    Modifier.fillMaxWidth(),
                    size = 16.sp,
                )
                Spacer(Modifier.height(24.dp))
                ExtrasCard(
                    onAutoColors = { draft = draft.autoColorsAll() },
                    onSample = {
                        if (draft.isEmpty) {
                            draft = SampleSchedule.build()
                        } else {
                            confirm = Confirm(
                                "Загрузить пример?",
                                "Текущее расписание будет заменено примером.",
                                "Загрузить",
                            ) { draft = SampleSchedule.build() }
                        }
                    },
                    onClear = {
                        confirm = Confirm(
                            "Стереть всё расписание?",
                            "Все уроки и цвета будут удалены.",
                            "Стереть",
                        ) { draft = ScheduleData(label = draft.label) }
                    },
                )
            }
        }
    }

    // ---------- окна ----------
    val e = edit
    if (e != null) {
        LessonDialog(
            initial = e.def,
            isNew = e.index < 0,
            onConfirm = { def ->
                val list = lessons.toMutableList()
                if (e.index < 0) {
                    list.add(def)
                } else if (e.index in list.indices) {
                    list[e.index] = def
                }
                draft = draft.withDay(day, list.sortedBy { it.start })
                edit = null
            },
            onDelete = {
                draft = draft.withDay(day, lessons.filterIndexed { i, _ -> i != e.index })
                edit = null
            },
            onDismiss = { edit = null },
        )
    }

    val ci = colorIdx
    if (ci != null) {
        val def = lessons.getOrNull(ci)
        if (def != null) {
            ColorDialog(
                title = def.name,
                hint = if (draft.hasDayColor(day, def.name)) {
                    "Цвет изменится только для дня: ${Schedule.dayFull.getValue(day)}"
                } else {
                    "Цвет изменится у этого предмета во все дни"
                },
                initial = draft.colorOf(day, def.name),
                onPick = { c ->
                    draft = draft.setColor(day, def.name, c)
                    colorIdx = null
                },
                onDismiss = { colorIdx = null },
            )
        }
    }

    if (showAutoTime) {
        val first = lessons.firstOrNull()
        val second = lessons.getOrNull(1)
        AutoTimeDialog(
            initStart = first?.start?.toMin() ?: 510,
            initDur = first?.durationMin?.coerceIn(5, 180) ?: 40,
            initBreak = if (first != null && second != null) {
                (second.start.toMin() - first.end.toMin()).coerceIn(0, 60)
            } else {
                10
            },
            onApply = { start, dur, brk, all ->
                var d2 = draft
                for (dow in DayOfWeek.values()) {
                    if (dow == day || (all && d2.lessonsOn(dow).isNotEmpty())) {
                        d2 = d2.withDay(dow, d2.lessonsOn(dow).retimed(start, dur, brk))
                    }
                }
                draft = d2
                showAutoTime = false
            },
            onDismiss = { showAutoTime = false },
        )
    }

    if (showCopy) {
        CopyDialog(
            from = day,
            onCopy = { targets ->
                draft = draft.copyDay(day, targets)
                showCopy = false
            },
            onDismiss = { showCopy = false },
        )
    }

    val c = confirm
    if (c != null) {
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = Card,
            title = { Txt(c.title, 18.sp, White, FontWeight.Bold) },
            text = { Txt(c.text, 15.sp, Muted) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    c.onYes()
                }) { Txt(c.yes, 16.sp, White, FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Txt("Отмена", 16.sp, Muted) }
            },
        )
    }
}

// =====================================================================
//  Верхняя панель, карточка урока, мелочи
// =====================================================================
@Composable
private fun EditorTopBar(topPad: Dp, canSave: Boolean, onBack: () -> Unit, onSave: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = topPad + 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GhostButton("← Назад", onBack, Modifier.width(116.dp))
        Txt("Расписание", 18.sp, White, FontWeight.Bold, modifier = Modifier.weight(1f), align = TextAlign.Center)
        Box(
            Modifier
                .width(116.dp)
                .alpha(if (canSave) 1f else 0.35f)
                .clip(RoundedCornerShape(50))
                .background(White)
                .then(if (canSave) Modifier.clickable { onSave() } else Modifier)
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Txt("Сохранить", 14.sp, Color.Black, FontWeight.Bold)
        }
    }
}

@Composable
private fun ProblemBanner(text: String) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(shape)
            .background(Color(0x33FF453A))
            .border(1.dp, Color(0x66FF453A), shape)
            .padding(12.dp),
    ) {
        Txt("Чтобы сохранить, поправь: $text", 13.sp, Color(0xFFFF8A80))
    }
}

@Composable
private fun ToolButton(text: String, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .clip(shape)
            .border(1.5.dp, Color(0xFF5A5A60), shape)
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, 13.sp, White, FontWeight.SemiBold, align = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun EditorLessonCard(
    index: Int,
    count: Int,
    def: LessonDef,
    color: Int,
    perDay: Boolean,
    dayLabel: String,
    problem: String?,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onEdit: () -> Unit,
    onColor: () -> Unit,
    onPerDay: () -> Unit,
    onAuto: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Brush.horizontalGradient(SubjectColors.gradient(color).map { Color(it) }))
                .border(1.dp, Line, shape)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // порядок: вверх / вниз (время остаётся на своих местах)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RoundBtn("↑", false, 14.sp, index > 0, onUp)
                Spacer(Modifier.height(4.dp))
                RoundBtn("↓", false, 14.sp, index < count - 1, onDown)
            }
            Spacer(Modifier.width(8.dp))
            // кружок цвета: нажми, чтобы выбрать цвет
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(color or (0xFF shl 24)))
                    .border(2.dp, White, CircleShape)
                    .clickable { onColor() },
            )
            Spacer(Modifier.width(10.dp))
            Column(
                Modifier
                    .weight(1f)
                    .clickable { onEdit() }
                    .padding(vertical = 4.dp),
            ) {
                Txt(def.name.ifBlank { "Без названия" }, 16.sp, White, FontWeight.SemiBold, maxLines = 2)
                Txt(
                    "${def.start} — ${def.end} · ${def.durationMin} мин",
                    12.sp, Color(0xFFB4B4BA),
                )
                if (def.room.isNotBlank()) {
                    val room = if (def.room.first().isDigit()) "каб. ${def.room}" else def.room
                    Txt(room, 12.sp, Color(0xFFB4B4BA))
                }
            }
            Spacer(Modifier.width(6.dp))
            // справа две кнопки: цвет только для этого дня и автоподбор цвета
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RoundBtn(dayLabel, perDay, 11.sp, true, onPerDay)
                Spacer(Modifier.height(6.dp))
                RoundBtn("✦", false, 16.sp, true, onAuto)
            }
        }
        if (problem != null) {
            Txt(problem, 12.sp, Danger, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
        }
    }
}

@Composable
private fun RoundBtn(text: String, active: Boolean, size: androidx.compose.ui.unit.TextUnit, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .alpha(if (enabled) 1f else 0.3f)
            .clip(CircleShape)
            .background(if (active) White else Color(0x66000000))
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, size, if (active) Color.Black else White, FontWeight.Bold, align = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun ExtrasCard(onAutoColors: () -> Unit, onSample: () -> Unit, onClear: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Card)
            .border(1.dp, Line, shape)
            .padding(18.dp),
    ) {
        Txt("Ещё", 16.sp, White, FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        GhostButton("✦  Подобрать цвета всем предметам", onAutoColors, Modifier.fillMaxWidth(), size = 14.sp)
        Spacer(Modifier.height(8.dp))
        GhostButton("Загрузить пример расписания", onSample, Modifier.fillMaxWidth(), size = 14.sp)
        Spacer(Modifier.height(8.dp))
        GhostButton("Стереть всё расписание", onClear, Modifier.fillMaxWidth(), color = Danger, size = 14.sp)
    }
}

// =====================================================================
//  Поле ввода и кнопки-степперы
// =====================================================================
@Composable
private fun EditField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth()) {
        Txt(label, 12.sp, Muted, FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = White, fontSize = 17.sp),
            cursorBrush = SolidColor(White),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Card2)
                .border(1.dp, Line, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Txt(placeholder, 17.sp, Dim)
                    inner()
                }
            },
        )
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .clip(shape)
            .border(1.dp, Color(0xFF5A5A60), shape)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(label, 15.sp, White, FontWeight.Bold)
    }
}

@Composable
private fun NumberStepper(value: Int, unit: String, step: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StepButton("−") { onChange((value - step).coerceAtLeast(min)) }
        Txt("$value $unit", 18.sp, White, FontWeight.Bold, modifier = Modifier.width(90.dp), align = TextAlign.Center)
        StepButton("+") { onChange((value + step).coerceAtMost(max)) }
    }
}

/** Время: крупные цифры и кнопки "минус/плюс час" и "минус/плюс минуты". */
@Composable
private fun TimeStepper(minutes: Int, onChange: (Int) -> Unit) {
    val m = ((minutes % 1440) + 1440) % 1440
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(fmtMin(m), 44.sp, White, FontWeight.Black)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StepButton("−1 ч") { onChange(m - 60) }
            StepButton("+1 ч") { onChange(m + 60) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StepButton("−5") { onChange(m - 5) }
            StepButton("−1") { onChange(m - 1) }
            StepButton("+1") { onChange(m + 1) }
            StepButton("+5") { onChange(m + 5) }
        }
    }
}

// =====================================================================
//  Окна
// =====================================================================
@Composable
private fun LessonDialog(
    initial: LessonDef,
    isNew: Boolean,
    onConfirm: (LessonDef) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var room by remember { mutableStateOf(initial.room) }
    var short by remember { mutableStateOf(initial.short) }
    var note by remember { mutableStateOf(initial.note) }
    var startMin by remember { mutableIntStateOf(initial.start.toMin()) }
    var dur by remember { mutableIntStateOf(initial.durationMin.coerceIn(5, 300)) }
    var error by remember { mutableStateOf<String?>(null) }
    var showTime by remember { mutableStateOf(false) }

    val endMin = (startMin + dur).coerceAtMost(1439)
    val err = error
    val shape = RoundedCornerShape(14.dp)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Card,
        title = { Txt(if (isNew) "Новый урок" else "Урок", 20.sp, White, FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                EditField("Название", name, { name = it; error = null }, "Например, Математика")
                Spacer(Modifier.height(12.dp))
                EditField("Кабинет", room, { room = it }, "313, Зал 2, Мастерская…")
                Spacer(Modifier.height(12.dp))
                Txt("Начало", 12.sp, Muted, FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .clip(shape)
                        .background(Card2)
                        .border(1.dp, Line, shape)
                        .clickable { showTime = true }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Txt(fmtMin(startMin), 22.sp, White, FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Txt("Длительность", 12.sp, Muted, FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                NumberStepper(dur, "мин", 5, 5, 300) { dur = it }
                Spacer(Modifier.height(4.dp))
                Txt("Закончится в ${fmtMin(endMin)}", 13.sp, Muted)
                Spacer(Modifier.height(12.dp))
                EditField("Коротко для виджета (необязательно)", short, { short = it }, "ИЗО")
                Spacer(Modifier.height(12.dp))
                EditField("Заметка (необязательно)", note, { note = it }, "Контрольная, принести тетрадь…")
                if (err != null) {
                    Spacer(Modifier.height(8.dp))
                    Txt(err, 13.sp, Danger)
                }
                if (!isNew) {
                    Spacer(Modifier.height(16.dp))
                    GhostButton("Удалить урок", onDelete, Modifier.fillMaxWidth(), color = Danger)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = name.trim()
                if (n.isEmpty()) {
                    error = "Введи название урока"
                } else {
                    onConfirm(
                        LessonDef(n, room.trim(), short.trim(), note.trim(), minToTime(startMin), minToTime(endMin)),
                    )
                }
            }) { Txt("Готово", 16.sp, White, FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Txt("Отмена", 16.sp, Muted) }
        },
    )

    if (showTime) {
        TimeDialog(
            title = "Начало урока",
            initial = startMin,
            onPick = {
                startMin = it
                showTime = false
            },
            onDismiss = { showTime = false },
        )
    }
}

@Composable
private fun TimeDialog(title: String, initial: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var m by remember { mutableIntStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Card,
        title = { Txt(title, 20.sp, White, FontWeight.Bold) },
        text = { TimeStepper(m) { m = it } },
        confirmButton = {
            TextButton(onClick = { onPick(((m % 1440) + 1440) % 1440) }) {
                Txt("Готово", 16.sp, White, FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Txt("Отмена", 16.sp, Muted) }
        },
    )
}

@Composable
private fun AutoTimeDialog(
    initStart: Int,
    initDur: Int,
    initBreak: Int,
    onApply: (Int, Int, Int, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var start by remember { mutableIntStateOf(initStart) }
    var dur by remember { mutableIntStateOf(initDur) }
    var brk by remember { mutableIntStateOf(initBreak) }
    var all by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Card,
        title = { Txt("Автовремя", 20.sp, White, FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Txt("Раскладывает уроки дня подряд: все одной длительности, между ними перемена.", 13.sp, Muted)
                Spacer(Modifier.height(14.dp))
                Txt("Первый урок начинается в", 12.sp, Muted, FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                TimeStepper(start) { start = it }
                Spacer(Modifier.height(14.dp))
                Txt("Длительность урока", 12.sp, Muted, FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                NumberStepper(dur, "мин", 5, 5, 180) { dur = it }
                Spacer(Modifier.height(14.dp))
                Txt("Перемена", 12.sp, Muted, FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                NumberStepper(brk, "мин", 5, 0, 60) { brk = it }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt("Применить ко всем дням", 14.sp, White, modifier = Modifier.weight(1f))
                    Switch(
                        checked = all,
                        onCheckedChange = { all = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = White,
                            checkedBorderColor = White,
                            uncheckedThumbColor = Muted,
                            uncheckedTrackColor = Card2,
                            uncheckedBorderColor = Line,
                        ),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(start, dur, brk, all) }) {
                Txt("Применить", 16.sp, White, FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Txt("Отмена", 16.sp, Muted) }
        },
    )
}

@Composable
private fun CopyDialog(from: DayOfWeek, onCopy: (Set<DayOfWeek>) -> Unit, onDismiss: () -> Unit) {
    var targets by remember { mutableStateOf(setOf<DayOfWeek>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Card,
        title = { Txt("Копировать день", 20.sp, White, FontWeight.Bold) },
        text = {
            Column {
                Txt(
                    "Копируем: ${Schedule.dayFull.getValue(from)}. Выбери дни, куда перенести уроки, " +
                        "время, кабинеты и цвета. Уроки в выбранных днях заменятся.",
                    13.sp, Muted,
                )
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (dow in DayOfWeek.values()) {
                        if (dow == from) continue
                        DayChip(
                            label = Schedule.dayShort.getValue(dow),
                            selected = dow in targets,
                            isToday = false,
                            modifier = Modifier.weight(1f),
                            onClick = { targets = if (dow in targets) targets - dow else targets + dow },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (targets.isNotEmpty()) onCopy(targets) }) {
                Txt("Копировать", 16.sp, if (targets.isEmpty()) Dim else White, FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Txt("Отмена", 16.sp, Muted) }
        },
    )
}

@Composable
private fun ColorDialog(
    title: String,
    hint: String,
    initial: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val init = remember { SubjectColors.hsvOf(initial) }
    var h by remember { mutableFloatStateOf(init[0]) }
    var s by remember { mutableFloatStateOf(init[1]) }
    var v by remember { mutableFloatStateOf(init[2].coerceIn(0.12f, 0.75f)) }
    val color = SubjectColors.hsv(h, s, v)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Card,
        title = { Txt("Цвет урока", 20.sp, White, FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                // превью — ровно так строка будет выглядеть в списке
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.horizontalGradient(SubjectColors.gradient(color).map { Color(it) }))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Txt(title.ifBlank { "Урок" }, 16.sp, White, FontWeight.SemiBold, maxLines = 1)
                }
                Spacer(Modifier.height(6.dp))
                Txt(hint, 12.sp, Muted)
                Spacer(Modifier.height(12.dp))
                for (row in SubjectColors.presets.chunked(5)) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        for (c in row) {
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .border(1.dp, Color(0x66FFFFFF), CircleShape)
                                    .clickable {
                                        val hsv = SubjectColors.hsvOf(c)
                                        h = hsv[0]
                                        s = hsv[1]
                                        v = hsv[2].coerceIn(0.12f, 0.75f)
                                    },
                            )
                        }
                    }
                }
                LabeledSlider("Оттенок", h, 0f..360f) { h = it }
                LabeledSlider("Насыщенность", s, 0f..1f) { s = it }
                LabeledSlider("Яркость", v, 0.12f..0.75f) { v = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(color) }) { Txt("Готово", 16.sp, White, FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Txt("Отмена", 16.sp, Muted) }
        },
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Txt(label, 12.sp, Muted, FontWeight.Medium)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = White,
                activeTrackColor = White,
                inactiveTrackColor = Color(0xFF3C3C41),
            ),
        )
    }
}
