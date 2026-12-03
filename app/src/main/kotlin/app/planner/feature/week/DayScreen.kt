package app.planner.feature.week

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.R
import app.planner.common.DayItem
import app.planner.common.DragItem
import app.planner.common.isMovable
import app.planner.common.rememberDragGroup
import app.planner.common.rememberDragState
import app.planner.common.AddSheet
import app.planner.common.DateTexts
import app.planner.common.DayItemRow
import app.planner.common.EditorTarget
import app.planner.common.EditorTargetSaver
import app.planner.common.SlotSaver
import app.planner.common.TaskEditorSheet
import app.planner.common.labelRes
import app.planner.core.designsystem.component.DashedRule
import app.planner.core.designsystem.component.SectionLabel
import app.planner.core.designsystem.theme.PlannerTheme
import app.planner.core.domain.model.PartOfDay
import app.planner.core.domain.model.Slot
import app.planner.core.domain.model.Task
import app.planner.core.domain.recurrence.Occurrence
import java.time.LocalDate
import java.time.LocalTime

private val HOURS = 6..23

/** Почасовая шкала одного дня: видно «окна», тап по свободному часу — поставить туда задачу. */
@Composable
fun DayScreen(
    date: LocalDate,
    onBack: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    contentPadding: PaddingValues,
    viewModel: WeekViewModel = hiltViewModel(),
) {
    // У экрана дня своя ViewModel: показываем неделю, в которую попадает этот день
    LaunchedEffect(date) { viewModel.showWeekOf(date) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pickSlot by rememberSaveable(stateSaver = SlotSaver) { mutableStateOf<Slot?>(null) }
    // Что открыто в редакторе: задача или правило повторения (с его повторением и паузой); null — закрыт
    var editing by rememberSaveable(stateSaver = EditorTargetSaver) {
        mutableStateOf<EditorTarget?>(
            null
        )
    }

    DayContent(
        date = date,
        state = state,
        contentPadding = contentPadding,
        onBack = onBack,
        onPickSlot = { pickSlot = it },
        onToggle = viewModel::toggle,
        onCompleteOccurrence = viewModel::completeOccurrence,
        onEdit = { editing = EditorTarget(it) },
        onReorderDay = viewModel::reorderDay,
    )

    pickSlot?.let { slot ->
        // Окно «Добавить» (AddSheet): заранее выбран этот день — и час, если нажали на него на шкале
        AddSheet(
            draft = Task(title = "", date = slot.date, partOfDay = slot.partOfDay, time = slot.time),
            lists = state.lists,
            today = state.today,
            onDismiss = { pickSlot = null },
            // На экране дня виден только он — задача на другой день получит «Записано на … · Показать»
            isShown = { it.date == date },
            onOpenGoal = onOpenGoal,
            candidates = state.unscheduled,
            goalTitles = state.goalTitles,
            onPick = { viewModel.schedule(it, slot); pickSlot = null },
        )
    }
    editing?.let { target ->
        TaskEditorSheet(
            target = target,
            lists = state.lists,
            today = state.today,
            onDismiss = { editing = null },
            // На экране дня видно только этот день — задача на другой день получит «Записано на … · Показать»
            onSave = { viewModel.save(it, listOf(date)) },
            onDelete = viewModel::delete,
            onPause = viewModel::pauseRule,
            onResume = viewModel::resumeRule,
            goals = state.goals,
            // День повторения: «Изменить все дни» открывает его правило в этом же редакторе
            rules = state.rules,
            onOpenRule = { rule -> editing = EditorTarget.forRule(rule, state.today) },
        )
    }
}

/**
 * Рисующая часть почасовой шкалы дня: только разметка, без ViewModel и шторок.
 * Её показывает превью в Android Studio (см. `WeekPreviews.kt`).
 *
 * @param onPickSlot нажали на пустое место — «без времени» или конкретный час.
 * @param onReorderDay новый порядок дел без времени в части дня (id по порядку) — их перетащили.
 */
@Composable
fun DayContent(
    date: LocalDate,
    state: WeekUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPickSlot: (Slot) -> Unit,
    onToggle: (Task) -> Unit,
    onCompleteOccurrence: (Occurrence) -> Unit,
    onEdit: (Task) -> Unit,
    onReorderDay: (ids: List<Long>) -> Unit,
) {
    val items = state.itemsByDay[date].orEmpty()
    val untimed = items.filter { it.time == null }
    val byHour = items.filter { it.time != null }.groupBy { it.time!!.hour }
    val paper = PlannerTheme.paper
    // groupBy собирает строки без времени по части дня; null — «в любое время», он последний
    val byPart = untimed.groupBy { it.partOfDay }
    // Сколько строк списка над часами: «без времени · добавить», если таких дел нет, или подписи частей дня и сами дела
    val rowsAboveHours = if (untimed.isEmpty()) 1 else byPart.size + untimed.size
    // Открываем шкалу ближе к текущему часу, а не с шести утра
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (date == state.today) {
            (LocalTime.now().hour - HOURS.first - 1).coerceAtLeast(0) + rowsAboveHours
        } else {
            0
        },
    )

    // Перетаскивание дел без времени (DragOrder.kt) — в каждой части дня своя группа
    val partGroups = (PartOfDay.entries + null).associateWith { part ->
        rememberDragGroup(byPart[part].orEmpty().filter { it.isMovable }, key = { it.key }) { order ->
            onReorderDay(order.mapNotNull { (it as? DayItem.TaskItem)?.task?.id })
        }
    }
    val reorderState = rememberDragState(listState, *partGroups.values.toTypedArray())

    @Composable
    fun ItemRow(item: DayItem) = DayItemRow(item, state.lists, state.goalTitles, onToggle, onCompleteOccurrence, onEdit)

    Column(
        Modifier
            .fillMaxSize()
            .padding(contentPadding)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 8.dp, end = 16.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    stringResource(R.string.cd_back)
                )
            }
            Column {
                Text(DateTexts.weekday(date), style = MaterialTheme.typography.titleLarge)
                Text(
                    DateTexts.dayMonth(date),
                    color = paper.inkMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)
        ) {
            if (untimed.isEmpty()) {
                item(key = "no_time") {
                    SectionLabel(stringResource(R.string.day_no_time))
                    Text(
                        stringResource(R.string.week_add),
                        color = paper.inkFaint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPickSlot(Slot(date)) }
                            .padding(vertical = 10.dp),
                    )
                }
            }
            // Без точного времени — по частям дня, как на «Сегодня»: «утро», «день», «вечер»,
            // «в любое время». Раньше всё это шло одним разделом «без времени», и задача,
            // которой поставили «день», выглядела так, будто изменение не сохранилось.
            // Каждая строка — отдельный элемент списка: так её можно перетащить внутри её части дня
            // (сначала дела, которые можно переставлять, потом дни повторений и сделанное)
            (PartOfDay.entries + null).forEach { part ->
                val partItems = byPart[part] ?: return@forEach
                item(key = "part_$part") {
                    SectionLabel(
                        stringResource(part?.labelRes() ?: R.string.part_anytime),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                val group = partGroups.getValue(part)
                items(group.items, key = { it.key }) { item ->
                    DragItem(reorderState, group, item) { ItemRow(item) }
                }
                items(partItems.filterNot { it.isMovable }, key = { it.key }) { item -> ItemRow(item) }
            }
            items(HOURS.toList(), key = { it }) { hour ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { onPickSlot(Slot(date, time = LocalTime.of(hour, 0))) },
                ) {
                    Text(
                        "%02d".format(hour),
                        color = paper.inkMuted,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .width(36.dp)
                            .padding(top = 4.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        DashedRule()
                        byHour[hour].orEmpty().forEach { item -> ItemRow(item) }
                    }
                }
            }
        }
    }
}
