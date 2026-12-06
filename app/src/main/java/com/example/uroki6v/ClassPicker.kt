package com.example.uroki6v

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val GRADES = (1..11).map { it.toString() }

/** Первый пункт "—" — без буквы (например, просто "6"). */
private val LETTERS = listOf(
    "—", "А", "Б", "В", "Г", "Д", "Е", "Ж", "З", "И", "К", "Л", "М", "Н",
    "О", "П", "Р", "С", "Т", "У", "Ф", "Х", "Ц", "Ч", "Ш", "Щ", "Э", "Ю", "Я",
)

/** Выбор класса двумя колёсиками: число 1–11 и буква. Результат вроде "6В" (или "" — убрать метку). */
@Composable
internal fun ClassPickerDialog(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val m = remember { Regex("^(\\d{1,2})\\s*(\\p{L}?)").find(current.trim()) }
    var gi by remember {
        mutableIntStateOf((m?.groupValues?.get(1)?.toIntOrNull() ?: 1).coerceIn(1, 11) - 1)
    }
    var li by remember {
        mutableIntStateOf(maxOf(0, LETTERS.indexOf(m?.groupValues?.get(2)?.uppercase() ?: "")))
    }
    val label = GRADES[gi] + (if (li == 0) "" else LETTERS[li])

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Card,
        title = { Txt("Класс: $label", 20.sp, White, FontWeight.Bold) },
        text = {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Wheel(GRADES, gi, { gi = it }, Modifier.weight(1f))
                    Wheel(LETTERS, li, { li = it }, Modifier.weight(1f))
                }
                if (current.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    GhostButton("Убрать метку", { onPick("") }, Modifier.fillMaxWidth(), color = Muted)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(label) }) { Txt("Готово", 16.sp, White, FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Txt("Отмена", 16.sp, Muted) }
        },
    )
}

/** Колесико: крутится пальцем, после остановки сам встаёт ровно на пункт; на пункт можно просто нажать. */
@Composable
private fun Wheel(items: List<String>, index: Int, onIndexChange: (Int) -> Unit, modifier: Modifier) {
    val itemH = 44.dp
    val itemPx = with(LocalDensity.current) { itemH.toPx() }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = index)
    val scope = rememberCoroutineScope()
    val sel = (state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > itemPx / 2f) 1 else 0)
        .coerceIn(0, items.lastIndex)

    LaunchedEffect(sel) { onIndexChange(sel) }
    LaunchedEffect(state.isScrollInProgress) {
        // доводим до ровного положения, только если колесико реально сбилось (иначе зациклимся)
        if (!state.isScrollInProgress &&
            (state.firstVisibleItemIndex != sel || state.firstVisibleItemScrollOffset != 0)
        ) {
            state.animateScrollToItem(sel)
        }
    }

    Box(modifier.height(itemH * 3), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(itemH)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x26FFFFFF)),
        )
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(vertical = itemH),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(items) { i, text ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(itemH)
                        .clickable { scope.launch { state.animateScrollToItem(i) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(
                        text,
                        if (i == sel) 26.sp else 20.sp,
                        if (i == sel) White else Muted,
                        FontWeight.Bold,
                    )
                }
            }
        }
    }
}
