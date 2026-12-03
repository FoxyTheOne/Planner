package app.planner.feature.lists

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ExtendedFloatingActionButton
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
import app.planner.common.DragItem
import app.planner.common.rememberDragGroup
import app.planner.common.rememberDragState
import app.planner.common.AddSheet
import app.planner.common.DateTexts
import app.planner.common.EditorTarget
import app.planner.common.EditorTargetSaver
import app.planner.common.RuleRow
import app.planner.common.ScheduleSheet
import app.planner.common.TaskEditorSheet
import app.planner.common.TaskListSaver
import app.planner.common.TaskSaver
import app.planner.common.listName
import app.planner.common.notePreview
import app.planner.common.pausedText
import app.planner.common.ruleScheduleText
import app.planner.core.designsystem.component.DashedRule
import app.planner.core.designsystem.component.SectionLabel
import app.planner.core.designsystem.component.TaskRow
import app.planner.core.designsystem.theme.PlannerTheme
import app.planner.core.domain.model.RecurrenceRule
import app.planner.core.domain.model.Slot
import app.planner.core.domain.model.Task
import app.planner.core.domain.model.TaskList
import app.planner.core.domain.recurrence.Recurrence
import app.planner.core.domain.reminder.Reminders

/**
 * Экран одного списка — второй уровень вкладки «Списки».
 *
 * Сверху стрелка назад (к оглавлению), цвет и название списка, карандаш —
 * переименовать, сменить цвет или удалить. Ниже задачи: запланированные остаются
 * здесь серыми, с датой, и уходят, только когда сделаны. У каждой задачи справа
 * календарик — быстро запланировать. «+ Задача» кладёт новую задачу в этот список.
 */
@Composable
fun ListDetailScreen(
    onBack: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    contentPadding: PaddingValues,
    viewModel: ListDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Что открыто в редакторе: задача или правило повторения; null — закрыт
    var editing by rememberSaveable(stateSaver = EditorTargetSaver) {
        mutableStateOf<EditorTarget?>(
            null
        )
    }
    var scheduling by rememberSaveable(stateSaver = TaskSaver) { mutableStateOf<Task?>(null) }
    // Открыто ли окно «Добавить» (кнопка «+»)
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingList by rememberSaveable(stateSaver = TaskListSaver) { mutableStateOf<TaskList?>(null) }

    // Список удалили (здесь или через оглавление) — возвращаемся к оглавлению
    val list = state.list
    if (state.loaded && list == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    ListDetailContent(
        state = state,
        contentPadding = contentPadding,
        onBack = onBack,
        onEditList = { editingList = it },
        onReorder = viewModel::reorder,
        onToggle = viewModel::toggle,
        onEdit = { editing = EditorTarget(it) },
        // Тап по повторению — его правило в том же редакторе, что и на других экранах
        onEditRule = { rule -> editing = EditorTarget.forRule(rule, state.today) },
        onSchedule = { scheduling = it },
        onAddTask = { adding = true },
    )

    // Шторки и диалоги рисуются поверх экрана, только когда соответствующая переменная не null
    // Окно «Добавить» (AddSheet) — то же, что на «Сегодня» и в «Неделе». Заранее выбран этот список,
    // поэтому блока «взять из списков» здесь нет (candidates не передаём)
    if (adding) {
        AddSheet(
            draft = Task(title = "", listId = state.list?.id),
            lists = state.allLists,
            today = state.today,
            onDismiss = { adding = false },
            // В списке видны все его задачи (и с датой тоже); в другом списке — «Записано в … · Показать»
            isShown = { it.listId == state.list?.id },
            onOpenGoal = onOpenGoal,
        )
    }
    editing?.let { target ->
        TaskEditorSheet(
            target = target,
            lists = state.allLists,
            today = state.today,
            onDismiss = { editing = null },
            onSave = viewModel::saveTask,
            onDelete = viewModel::delete,
            onPause = viewModel::pauseRule,
            onResume = viewModel::resumeRule,
        )
    }
    scheduling?.let { task ->
        ScheduleSheet(
            today = state.today,
            // Уже запланированная задача — шторка открывается на её дне и времени, а не «с нуля»
            initial = task.date?.let { Slot(it, task.partOfDay, task.time) },
            onDismiss = { scheduling = null },
            onConfirm = { slot, reminder ->
                viewModel.schedule(task, slot, reminder); scheduling = null
            },
            withReminder = true,
            initialReminder = task.reminder,
        )
    }
    editingList?.let { l ->
        ListDialog(
            initial = l,
            checkName = { viewModel.checkListName(it, l.id) },
            onDismiss = { editingList = null },
            onSave = { viewModel.saveList(it); editingList = null },
            onDelete = { viewModel.deleteList(it); editingList = null },
        )
    }
}

/**
 * Рисующая часть экрана списка: только разметка, без ViewModel и шторок.
 * Её показывает превью в Android Studio (см. `ListsPreviews.kt`).
 */
@Composable
fun ListDetailContent(
    state: ListDetailUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onEditList: (TaskList) -> Unit,
    onReorder: (ids: List<Long>) -> Unit,
    onToggle: (Task) -> Unit,
    onEdit: (Task) -> Unit,
    onEditRule: (RecurrenceRule) -> Unit,
    onSchedule: (Task) -> Unit,
    onAddTask: () -> Unit,
) {
    val paper = PlannerTheme.paper
    val list = state.list
    // Перетаскивание задач без даты (DragOrder.kt). Новый порядок — в базу, когда отпустили
    val listState = rememberLazyListState()
    val taskGroup = rememberDragGroup(state.tasks.filter { it.date == null }, key = { it.id }) { order ->
        onReorder(order.map { it.id })
    }
    val reorderState = rememberDragState(listState, taskGroup)

    // Одна строка задачи — одинаковая и у тех, что без даты (их перетаскивают), и у запланированных
    @Composable
    fun TaskLine(task: Task) {
        TaskRow(
            title = task.title,
            done = task.isDone,
            onToggle = { onToggle(task) },
            onClick = { onEdit(task) },
            subtitle = task.notePreview,
            dimmed = task.isScheduled,
            reminder = Reminders.hasReminder(task),
            trailingBadge = task.date?.let(DateTexts::shortDay),
            toggleDescription = stringResource(R.string.cd_mark_done),
            trailing = {
                IconButton(onClick = { onSchedule(task) }) {
                    Icon(
                        Icons.Outlined.CalendarMonth,
                        stringResource(R.string.schedule_title),
                        tint = paper.inkMuted
                    )
                }
            },
        )
        DashedRule()
    }
    Box(
        Modifier
            .fillMaxSize()
            .padding(contentPadding)
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, end = 8.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        stringResource(R.string.cd_back)
                    )
                }
                if (list != null) {
                    ListDot(if (list.isInbox) null else paper.label(list.color))
                    Text(
                        listName(list),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .weight(1f),
                    )
                    // «Без списка» служебный — его нельзя переименовать или удалить
                    if (!list.isInbox) {
                        IconButton(onClick = { onEditList(list) }) {
                            Icon(
                                Icons.Outlined.Edit,
                                stringResource(R.string.cd_edit_list),
                                tint = paper.inkMuted
                            )
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 12.dp,
                    top = 4.dp,
                    bottom = 96.dp
                )
            ) {
                if (state.loaded && state.tasks.isEmpty() && state.rules.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.list_empty),
                            color = paper.inkMuted,
                            modifier = Modifier.padding(top = 16.dp, end = 8.dp)
                        )
                    }
                }
                // Задачи без даты («когда-нибудь») можно переставить: подержать и тащить (DragOrder.kt).
                // Запланированные — ниже, по дате: их порядок задаёт календарь
                items(taskGroup.items, key = { it.id }) { task ->
                    DragItem(reorderState, taskGroup, task) { TaskLine(task) }
                }
                items(state.tasks.filter { it.date != null }, key = { it.id }) { task ->
                    // animateItem — плавное перемещение строки, когда задача меняет место в списке
                    Column(Modifier.animateItem()) { TaskLine(task) }
                }
                // Повторения этого списка — отдельным разделом внизу: это не дела «когда-нибудь»,
                // а расписание, поэтому без галочки. Тап — редактор повторения
                if (state.rules.isNotEmpty()) {
                    item(key = "repeats") {
                        SectionLabel(
                            stringResource(R.string.list_repeats),
                            modifier = Modifier.padding(top = 16.dp),
                        )
                    }
                    items(state.rules, key = { "rule_${it.id}" }) { rule ->
                        Column(Modifier.animateItem()) {
                            RuleRow(
                                rule,
                                state.today,
                                // На паузе — до какого дня, иначе — как часто и когда
                                subtitle = Recurrence.activePause(rule, state.today)
                                    ?.let { pausedText(it) }
                                    ?: ruleScheduleText(rule),
                                onClick = { onEditRule(rule) },
                            )
                            DashedRule()
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onAddTask,
            icon = { Icon(Icons.Outlined.Add, null) },
            text = { Text(stringResource(R.string.action_new_task)) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        )
    }
}
