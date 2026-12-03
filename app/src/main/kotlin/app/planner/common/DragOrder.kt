package app.planner.common

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.planner.R
import app.planner.core.designsystem.theme.PlannerTheme
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState

/*
 * ПЕРЕТАСКИВАНИЕ СТРОК — одно на все экраны, где порядок задаёт сам человек:
 * привычки и лекарства, списки, цели, задачи без даты в списке, дела без времени на «Сегодня»
 * и на экране дня. (Шаги цели перетаскиваются по-своему — между этапами, см. GoalScreen.)
 *
 * Как это работает (библиотека Reorderable):
 * 1. Подержали строку — она «приподнимается» (тень), её можно тащить.
 * 2. Пока тащат, порядок меняется только здесь, в памяти экрана ([DragGroup.items]): строки
 *    расступаются, база не трогается — иначе на каждый сдвиг на строку была бы запись.
 * 3. Отпустили — новый порядок один раз уходит в базу ([DragGroup.commit] → onCommit экрана).
 *
 * В одном списке на экране может быть несколько групп: на «Привычках» — привычки и лекарства,
 * на «Сегодня» — каждая часть дня. Строку тащат только внутри её группы: привычку нельзя «уронить»
 * между лекарствами, а утреннее дело — в вечер.
 *
 * Для TalkBack у каждой строки есть действия «Выше» и «Ниже»: тащить пальцем, не видя экрана, неудобно.
 */

/**
 * Группа строк, которые можно переставлять между собой.
 *
 * @param keyOf ключ строки — тот же, что у элемента LazyColumn (`items(..., key = …)`): по нему
 *   библиотека сообщает, какую строку куда тащат.
 */
class DragGroup<T>(
    private val initial: List<T>,
    private val keyOf: (T) -> Any,
    private val onCommit: (List<T>) -> Unit,
) {
    /** Строки в текущем порядке — их и рисует экран. Пока тащат, он меняется только здесь. */
    var items by mutableStateOf(initial)
        private set

    fun key(item: T): Any = keyOf(item)

    /**
     * Строку с ключом [fromKey] тащат на место строки [toKey]. Обе должны быть из этой группы —
     * иначе false (значит, это строка другой группы, заголовок или подсказка).
     */
    fun move(fromKey: Any, toKey: Any): Boolean {
        val from = items.indexOfFirst { keyOf(it) == fromKey }
        val to = items.indexOfFirst { keyOf(it) == toKey }
        if (from < 0 || to < 0) return false
        items = items.toMutableList().apply { add(to, removeAt(from)) }
        return true
    }

    /**
     * Записать текущий порядок (строку отпустили). Только если он правда изменился: подержали строку
     * и отпустили на том же месте (или утащили и вернули) — в базу писать нечего.
     */
    fun commit() {
        if (items != initial) onCommit(items)
    }

    /** Сдвинуть строку на [by] мест (−1 — выше, +1 — ниже) и сразу записать — для TalkBack. */
    fun moveBy(item: T, by: Int) {
        val index = items.indexOf(item)
        val target = index + by
        if (index < 0 || target !in items.indices) return
        items = items.toMutableList().apply { add(target, removeAt(index)) }
        commit()
    }
}

/**
 * Группа для экрана. remember(items): пришли новые данные из базы (добавили, переименовали,
 * записался новый порядок) — группа начинается заново с них.
 * rememberUpdatedState — чтобы группа всегда звала свежий [onCommit], даже если экран его пересоздал.
 */
@Composable
fun <T> rememberDragGroup(items: List<T>, key: (T) -> Any, onCommit: (List<T>) -> Unit): DragGroup<T> {
    val commit by rememberUpdatedState(onCommit)
    return remember(items) { DragGroup(items, key) { commit(it) } }
}

/**
 * Состояние перетаскивания для одного LazyColumn ([listState]) с группами [groups].
 * Строку сдвинули на место соседней — порядок меняет та группа, к которой обе строки относятся,
 * и телефон чуть вибрирует («щелчок» на каждую строку).
 */
@Composable
fun rememberDragState(listState: LazyListState, vararg groups: DragGroup<*>): ReorderableLazyListState {
    val haptic = LocalHapticFeedback.current
    // Группы пересоздаются, когда приходят новые данные, — берём всегда самые свежие
    val current by rememberUpdatedState(groups.toList())
    return rememberReorderableLazyListState(listState) { from, to ->
        if (current.any { it.move(from.key, to.key) }) {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }
}

/**
 * Строка, которую можно перетащить: подержать — и тащить в любом месте строки (обычный тап
 * по-прежнему открывает её). Взятая строка чуть приподнимается: тень и бумажный фон под ней.
 * Вызывается внутри `items { … }` у LazyColumn (отсюда LazyItemScope).
 *
 * @param shape форма строки — чтобы тень повторяла её: у карточек цели углы скруглены.
 */
@Composable
fun <T> LazyItemScope.DragItem(
    state: ReorderableLazyListState,
    group: DragGroup<T>,
    item: T,
    shape: Shape = RectangleShape,
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val upLabel = stringResource(R.string.action_move_up)
    val downLabel = stringResource(R.string.action_move_down)
    ReorderableItem(state, key = group.key(item)) { isDragging ->
        val elevation by animateDpAsState(if (isDragging) 6.dp else 0.dp)
        Surface(shadowElevation = elevation, color = PlannerTheme.paper.paper, shape = shape) {
            Column(
                Modifier
                    .longPressDraggableHandle(
                        onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onDragStopped = {
                            haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                            group.commit()
                        },
                    )
                    // «Выше» / «Ниже» в меню действий TalkBack. true — «выполнено»: TalkBack поймёт, что сработало
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(upLabel) { group.moveBy(item, -1); true },
                            CustomAccessibilityAction(downLabel) { group.moveBy(item, +1); true },
                        )
                    },
            ) { content() }
        }
    }
}
