package com.example.uroki6v

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

// ---------- Палитра: чёрный / графит / белый ----------
internal val Bg = Color(0xFF0A0A0B)
internal val Card = Color(0xFF151517)
internal val Card2 = Color(0xFF212125)
internal val Line = Color(0xFF2E2E33)
internal val Muted = Color(0xFF8E8E95)
internal val White = Color.White
internal val Dim = Color(0xFF6A6A70)

@Composable
fun UrokiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = White,
            onPrimary = Color.Black,
            background = Bg,
            onBackground = White,
            surface = Card,
            onSurface = White,
        ),
        content = content,
    )
}

private enum class RowStatus { DONE, CURRENT, LATER }

@Composable
internal fun Txt(
    text: String,
    size: TextUnit,
    color: Color = White,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    spacing: TextUnit = TextUnit.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text = text,
        modifier = modifier,
        textAlign = align,
        maxLines = maxLines,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontWeight = weight,
            letterSpacing = spacing,
            lineHeight = lineHeight,
            fontFeatureSettings = "tnum",
        ),
    )
}

// =====================================================================
//  Главный экран: либо "домой" (таймер и уроки), либо редактор расписания
// =====================================================================
@Composable
fun ScheduleScreen() {
    var editing by remember { mutableStateOf(false) }
    if (editing) {
        EditorScreen(onClose = { editing = false })
    } else {
        HomeScreen(onEdit = { editing = true })
    }
}

@Composable
private fun HomeScreen(onEdit: () -> Unit) {
    val ctx = LocalContext.current

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val t = System.currentTimeMillis()
            now = t
            val since = Schedule.msSinceLessonEnd(t)
            delay(if (since < Schedule.CONFETTI_MS) 33L else 250L)
        }
    }

    var notifyOn by remember { mutableStateOf(Prefs.notifyEnabled(ctx)) }
    var selected by remember { mutableStateOf<DayOfWeek?>(null) }
    var pickLabel by remember { mutableStateOf(false) }

    val configured = Schedule.isConfigured
    val days = Schedule.schoolDays
    val zdt = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    val today = zdt.toLocalDate()
    val nowTime = zdt.toLocalTime()
    val shownDay = selected?.takeIf { it in days }
        ?: (if (today.dayOfWeek in days) today.dayOfWeek else days.firstOrNull() ?: DayOfWeek.MONDAY)
    val shownLessons = Schedule.week[shownDay].orEmpty()
    val isToday = shownDay == today.dayOfWeek
    val nextIdx = if (isToday) shownLessons.indexOfFirst { nowTime < it.start } else -1
    val since = Schedule.msSinceLessonEnd(now)

    val bars = WindowInsets.systemBars.asPaddingValues()

    Box(Modifier.fillMaxSize().background(Bg)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = bars.calculateTopPadding() + 14.dp,
                bottom = bars.calculateBottomPadding() + 32.dp,
            ),
        ) {
            item { Header(now) { pickLabel = true } }
            item {
                Spacer(Modifier.height(18.dp))
                if (configured) HeroCard(now) else EmptyHero(onEdit)
                Spacer(Modifier.height(28.dp))
            }
            if (configured) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (dow in days) {
                            DayChip(
                                label = Schedule.dayShort.getValue(dow),
                                selected = dow == shownDay,
                                isToday = dow == today.dayOfWeek,
                                modifier = Modifier.weight(1f),
                                onClick = { selected = dow },
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt(
                                if (isToday) "Сегодня" else Schedule.dayFull.getValue(shownDay),
                                24.sp, White, FontWeight.Bold,
                            )
                            Txt("уроков: ${shownLessons.size}", 14.sp, Muted)
                        }
                        EditPill(onEdit)
                    }
                    Spacer(Modifier.height(14.dp))
                }
                itemsIndexed(shownLessons) { i, lesson ->
                    val status = when {
                        !isToday -> RowStatus.LATER
                        nowTime >= lesson.end -> RowStatus.DONE
                        nowTime >= lesson.start -> RowStatus.CURRENT
                        else -> RowStatus.LATER
                    }
                    LessonRow(i + 1, lesson, status, isNext = isToday && i == nextIdx)
                }
            } else {
                item { EmptyListCard(onEdit) }
            }
            item {
                Spacer(Modifier.height(22.dp))
                SettingsCard(
                    notifyOn = notifyOn,
                    onToggle = { v ->
                        notifyOn = v
                        Prefs.setNotifyEnabled(ctx, v)
                        if (v) {
                            Scheduler.sync(ctx)
                        } else {
                            ctx.stopService(Intent(ctx, LessonService::class.java))
                        }
                    },
                    onBattery = { openBatterySettings(ctx) },
                )
            }
        }

        if (pickLabel) {
            ClassPickerDialog(
                current = Schedule.data.label,
                onPick = { label ->
                    ScheduleStore.save(ctx, Schedule.data.copy(label = label))
                    pickLabel = false
                },
                onDismiss = { pickLabel = false },
            )
        }

        // Конфетти поверх всего экрана
        if (since < Schedule.CONFETTI_MS) {
            Canvas(Modifier.fillMaxSize()) {
                drawIntoCanvas { c ->
                    Confetti.draw(
                        c.nativeCanvas, size.width, size.height,
                        since / 1000f, Schedule.CONFETTI_MS / 1000f,
                        unit = density, fall = 1f, spawn = 1.2f, count = 110,
                    )
                }
            }
        }
    }
}

private fun openBatterySettings(ctx: Context) {
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (e: Exception) {
        try {
            ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e2: Exception) {
        }
    }
}

// =====================================================================
//  Шапка: слева класс (нажми — откроются колёсики), по центру день и дата, справа часы.
//  Плашки слева и справа одинакового размера, текст строго по центру.
// =====================================================================
@Composable
private fun Header(now: Long, onLabelClick: () -> Unit) {
    val zdt = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    val date = zdt.toLocalDate()
    val clock = zdt.hour.toString().padStart(2, '0') + ":" + zdt.minute.toString().padStart(2, '0')
    val label = Schedule.data.label
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SideBadge(
            label.ifBlank { "Класс" },
            when {
                label.isBlank() -> 14.sp
                label.length <= 2 -> 21.sp
                else -> 16.sp
            },
            onLabelClick,
        )
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(Schedule.dayFull.getValue(date.dayOfWeek), 20.sp, White, FontWeight.Bold, align = TextAlign.Center)
            Txt(
                "${date.dayOfMonth} ${Schedule.monthsGen[date.monthValue - 1]}",
                14.sp, Muted, align = TextAlign.Center,
            )
        }
        SideBadge(clock, 17.sp)
    }
}

@Composable
private fun SideBadge(text: String, size: TextUnit, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .width(76.dp)
            .height(46.dp)
            .clip(shape)
            .border(2.dp, White, shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, size, White, FontWeight.Black, align = TextAlign.Center)
    }
}

// =====================================================================
//  Большая карточка "сейчас". Всё по центру и один и тот же каркас
//  в любом состоянии: метка → название → две одинаковые плитки → полоска.
// =====================================================================
@Composable
private fun HeroCard(now: Long) {
    val st = Schedule.stateAt(now)
    val since = Schedule.msSinceLessonEnd(now)
    val shape = RoundedCornerShape(32.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 300.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF262629), Color(0xFF0D0D0F))))
            .border(2.dp, Color.White, shape)
            .padding(horizontal = 20.dp, vertical = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            since < Schedule.CONFETTI_MS -> EndedContent()
            st is LessonState.Active -> ActiveContent(st, now)
            st is LessonState.Break -> BreakContent(st, now)
            st is LessonState.Waiting -> WaitingContent(st, now)
            else -> {}
        }
    }
}

private class Tile(val label: String, val value: String)

private class BarData(val fraction: Float, val left: String, val right: String)

@Composable
private fun HeroBody(
    chip: String,
    title: String,
    sub: String?,
    leftTile: Tile,
    rightTile: Tile,
    bar: BarData?,
    footer: String? = null,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Chip(chip)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().heightIn(min = 76.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(
                    title, 28.sp, White, FontWeight.Bold,
                    align = TextAlign.Center, lineHeight = 32.sp, maxLines = 2,
                )
                if (sub != null) {
                    Spacer(Modifier.height(3.dp))
                    Txt(sub, 14.sp, Muted, align = TextAlign.Center, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoTile(leftTile, Modifier.weight(1f))
            InfoTile(rightTile, Modifier.weight(1f))
        }
        if (bar != null) {
            Spacer(Modifier.height(18.dp))
            PlayerBar(bar.fraction, bar.left, bar.right)
        }
        if (footer != null) {
            Spacer(Modifier.height(14.dp))
            Txt(footer, 14.sp, Muted, align = TextAlign.Center, maxLines = 2)
        }
    }
}

/** Плитка с подписью и крупным значением. Две такие стоят рядом и всегда одного размера. */
@Composable
private fun InfoTile(tile: Tile, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    val len = tile.value.length
    val size = when {
        len <= 5 -> 32.sp
        len <= 8 -> 25.sp
        else -> 19.sp
    }
    Column(
        modifier
            .height(82.dp)
            .clip(shape)
            .background(Color(0x14FFFFFF))
            .border(1.dp, Line, shape)
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Txt(tile.label, 11.sp, Muted, FontWeight.SemiBold, align = TextAlign.Center, spacing = 1.2.sp, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Txt(tile.value, size, White, FontWeight.Black, align = TextAlign.Center, maxLines = 1)
    }
}

private fun roomTitle(lesson: Lesson): String =
    if (lesson.room.firstOrNull()?.isDigit() == true) "КАБИНЕТ" else "МЕСТО"

@Composable
private fun ActiveContent(st: LessonState.Active, now: Long) {
    val total = (st.endMs - st.startMs).coerceAtLeast(1L)
    val elapsed = (now - st.startMs).coerceIn(0L, total)
    HeroBody(
        chip = "Урок ${st.number} из ${st.total}",
        title = st.lesson.name,
        sub = st.lesson.note,
        leftTile = Tile(roomTitle(st.lesson), st.lesson.room.ifBlank { "—" }),
        rightTile = Tile("ОСТАЛОСЬ", remainingText(st.endMs - now)),
        bar = BarData(elapsed.toFloat() / total, st.lesson.start.toString(), st.lesson.end.toString()),
    )
}

@Composable
private fun BreakContent(st: LessonState.Break, now: Long) {
    val total = (st.endMs - st.startMs).coerceAtLeast(1L)
    val elapsed = (now - st.startMs).coerceIn(0L, total)
    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    val prevEnd = Schedule.lessonsOn(today).getOrNull(st.number - 2)?.end?.toString() ?: ""
    HeroBody(
        chip = "Перемена · далее",
        title = st.next.name,
        sub = null,
        leftTile = Tile(roomTitle(st.next), st.next.room.ifBlank { "—" }),
        rightTile = Tile("ДО УРОКА", remainingText(st.endMs - now)),
        bar = BarData(elapsed.toFloat() / total, prevEnd, st.next.start.toString()),
    )
}

@Composable
private fun WaitingContent(st: LessonState.Waiting, now: Long) {
    if (st.dayOffset == 0) {
        HeroBody(
            chip = "Скоро уроки",
            title = st.next.name,
            sub = "Первый урок",
            leftTile = Tile(roomTitle(st.next), st.next.room.ifBlank { "—" }),
            rightTile = Tile("ДО НАЧАЛА", remainingText(st.startMs - now)),
            bar = null,
        )
    } else {
        val todayDate = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        val finishedToday = Schedule.lessonsOn(todayDate).isNotEmpty()
        val dayLabel = when (st.dayOffset) {
            1 -> "Завтра"
            else -> Schedule.dayFull.getValue(st.date.dayOfWeek)
        }
        HeroBody(
            chip = if (finishedToday) "Уроки закончились" else "Сегодня без уроков",
            title = if (finishedToday) "На сегодня всё" else "Выходной",
            sub = if (finishedToday) "Хорошего вечера" else "Отдыхай",
            leftTile = Tile(dayLabel.uppercase(), st.next.start.toString()),
            rightTile = Tile(roomTitle(st.next), st.next.room.ifBlank { "—" }),
            bar = null,
            footer = "Первый урок — ${st.next.name}",
        )
    }
}

@Composable
private fun EndedContent() {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 256.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Txt("Урок окончен!", 38.sp, White, FontWeight.Black, align = TextAlign.Center)
    }
}

// =====================================================================
//  Пустое состояние (расписание ещё не настроено) и кнопки
// =====================================================================
@Composable
private fun EmptyHero(onEdit: () -> Unit) {
    val shape = RoundedCornerShape(32.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 300.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF262629), Color(0xFF0D0D0F))))
            .border(2.dp, Color.White, shape)
            .padding(horizontal = 20.dp, vertical = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Chip("Расписание пустое")
            Spacer(Modifier.height(16.dp))
            Txt(
                "Пока ничего не настроено", 28.sp, White, FontWeight.Bold,
                align = TextAlign.Center, lineHeight = 32.sp,
            )
            Spacer(Modifier.height(8.dp))
            Txt(
                "Добавь уроки, время и кабинеты — и здесь появятся таймер до конца урока и расписание",
                14.sp, Muted, align = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            PrimaryButton("Настроить", onEdit)
        }
    }
}

@Composable
private fun EmptyListCard(onEdit: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Card)
            .border(1.dp, Line, shape)
            .padding(horizontal = 20.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Txt("Здесь будут твои уроки", 18.sp, White, FontWeight.SemiBold, align = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Txt("Пока список пуст", 14.sp, Muted, align = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Редактировать", onEdit)
    }
}

/** Белая кнопка-таблетка. */
@Composable
internal fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .clip(shape)
            .background(White)
            .clickable { onClick() }
            .padding(horizontal = 28.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, 16.sp, Color.Black, FontWeight.Bold, align = TextAlign.Center)
    }
}

/** Кнопка с контуром. */
@Composable
internal fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = White,
    size: TextUnit = 14.sp,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .clip(shape)
            .border(1.5.dp, Color(0xFF5A5A60), shape)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, size, color, FontWeight.SemiBold, align = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun EditPill(onClick: () -> Unit) {
    GhostButton("✎  Править", onClick)
}

// =====================================================================
//  Мелкие элементы
// =====================================================================
@Composable
private fun Chip(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Card2)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Txt(text, 13.sp, Color(0xFFD4D4D9), FontWeight.SemiBold)
    }
}

@Composable
private fun RoomPill(text: String, filled: Boolean) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .clip(shape)
            .then(if (filled) Modifier.background(White) else Modifier.border(1.5.dp, Color(0xFF5A5A60), shape))
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Txt(text, 15.sp, if (filled) Color.Black else White, FontWeight.Bold)
    }
}

/** Полоска как в плеере: слева сколько прошло, справа сколько осталось. */
@Composable
private fun PlayerBar(fraction: Float, left: String, right: String) {
    Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(20.dp)) {
            val r = 9.dp.toPx()
            val th = 6.dp.toPx()
            val cy = size.height / 2f
            val x0 = r
            val x1 = size.width - r
            val x = x0 + (x1 - x0) * fraction.coerceIn(0f, 1f)
            drawRoundRect(
                Color(0xFF3C3C41), Offset(x0, cy - th / 2f), Size(x1 - x0, th), CornerRadius(th / 2f),
            )
            drawRoundRect(
                Color.White, Offset(x0, cy - th / 2f), Size(x - x0, th), CornerRadius(th / 2f),
            )
            drawCircle(Color.White, r, Offset(x, cy))
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Txt(left, 14.sp, Muted, FontWeight.Medium)
            Txt(right, 14.sp, Muted, FontWeight.Medium)
        }
    }
}

@Composable
internal fun DayChip(
    label: String,
    selected: Boolean,
    isToday: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (selected) White else Card)
            .then(if (!selected && isToday) Modifier.border(2.dp, White, shape) else Modifier.border(1.dp, Line, shape))
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(label, 15.sp, if (selected) Color.Black else White, FontWeight.Bold)
    }
}

@Composable
private fun LessonRow(index: Int, lesson: Lesson, status: RowStatus, isNext: Boolean) {
    val shape = RoundedCornerShape(22.dp)
    val current = status == RowStatus.CURRENT
    val fade = if (status == RowStatus.DONE) 0.4f else 1f
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .alpha(fade)
            .clip(shape)
            .background(Brush.horizontalGradient(SubjectColors.gradient(lesson.color).map { Color(it) }))
            .border(if (current) 2.dp else 1.dp, if (current) White else Line, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (current) White else Color(0x66000000)),
            contentAlignment = Alignment.Center,
        ) {
            Txt(
                if (status == RowStatus.DONE) "✓" else index.toString(),
                15.sp,
                if (current) Color.Black else White,
                FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(lesson.name, 17.sp, White, FontWeight.SemiBold, maxLines = 2)
            val time = "${lesson.start} — ${lesson.end}"
            Txt(if (isNext) "$time, следующий" else time, 13.sp, Color(0xFFB4B4BA))
        }
        if (lesson.roomLabel.isNotBlank()) {
            Spacer(Modifier.width(10.dp))
            RoomPill(lesson.roomLabel, filled = current)
        }
    }
}

@Composable
private fun SettingsCard(notifyOn: Boolean, onToggle: (Boolean) -> Unit, onBattery: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Card)
            .border(1.dp, Line, shape)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt("Уведомление на уроках", 16.sp, White, FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Txt("Появляется перед первым уроком и пропадает после последнего звонка", 13.sp, Muted)
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = notifyOn,
                onCheckedChange = onToggle,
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
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().clickable { onBattery() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Txt("Работа в фоне", 16.sp, White, FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Txt("Если уведомление пропадает посреди урока, разреши приложению работать без ограничений", 13.sp, Muted)
            }
            Spacer(Modifier.width(12.dp))
            Txt("Открыть", 15.sp, White, FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Spacer(Modifier.height(14.dp))
        Txt("Виджет: удерживай палец на рабочем столе, выбери «Виджеты» и найди «Мои уроки» (там два виджета: полоска и «урок и дальше»)", 13.sp, Muted)
    }
}
