package app.planner.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.R
import app.planner.common.DragItem
import app.planner.common.isMovable
import app.planner.common.rememberDragGroup
import app.planner.common.rememberDragState
import app.planner.common.AddSheet
import app.planner.common.DateTexts
import app.planner.common.DayItem
import app.planner.common.DayItemRow
import app.planner.common.EditorTarget
import app.planner.common.EditorTargetSaver
import app.planner.common.MedicationEditor
import app.planner.common.MedicationTarget
import app.planner.common.MedicationTargetSaver
import app.planner.common.RuleRow
import app.planner.common.ScheduleSheet
import app.planner.common.TaskEditorSheet
import app.planner.common.TaskSaver
import app.planner.common.asTask
import app.planner.common.doseText
import app.planner.common.pausedText
import app.planner.core.designsystem.component.DashedRule
import app.planner.core.designsystem.component.HabitPill
import app.planner.core.designsystem.component.SectionLabel
import app.planner.core.designsystem.component.TaskRow
import app.planner.core.designsystem.theme.PlannerTheme
import app.planner.core.domain.medication.Dose
import app.planner.core.domain.model.Medication
import app.planner.core.domain.model.RecurrenceRule
import app.planner.core.domain.model.Slot
import app.planner.core.domain.model.Task
import app.planner.core.domain.recurrence.HabitDay
import app.planner.core.domain.recurrence.Occurrence
import app.planner.core.domain.recurrence.Recurrence
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalTime

/**
 * Экран «Сегодня» — главный экран приложения.
 *
 * Сверху день недели и прогресс («2 из 5»), баннер незавершённого, затем задачи по частям дня:
 * утро, день, вечер, «в любое время». Внизу — превью завтрашнего дня (важно увидеть
 * заранее, например, приём у врача). Кнопка «+» добавляет задачу на сегодня.
 *
 * Жесты: свайп влево — перенести на завтра, свайп вправо — выбрать другую дату.
 * Тап по задаче — открыть редактор, тап по квадратику — отметить выполненной.
 *
 * @param contentPadding отступы от нижней панели навигации и системных полос (приходят из Scaffold).
 * @param onOpenGoal открыть цель — ту, что только что создали в окне «Добавить».
 */
@Composable
fun TodayScreen(
    onOpenSettings: () -> Unit,
    onOpenHabits: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    contentPadding: PaddingValues,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Что открыто в редакторе: задача или правило повторения (с его повторением и паузой); null — закрыт
    var editing by rememberSaveable(stateSaver = EditorTargetSaver) {
        mutableStateOf<EditorTarget?>(
            null
        )
    }
    var scheduling by rememberSaveable(stateSaver = TaskSaver) { mutableStateOf<Task?>(null) }
    // Открыто ли окно «Добавить» (кнопка «+»)
    var adding by rememberSaveable { mutableStateOf(false) }
    var showOverdue by rememberSaveable { mutableStateOf(false) }
    // Разобрали всё — шторке больше нечего показывать, закрываем её сами (не заставляем жать «Не сейчас»).
    // LaunchedEffect срабатывает, когда меняется ключ: стало пусто — закрыли
    val nothingOverdue = state.overdueCount == 0
    LaunchedEffect(nothingOverdue) { if (nothingOverdue) showOverdue = false }
    // С полуночи до пяти утра под привычками — ещё и вчерашние (HabitDay.showsYesterday).
    // produceState — значение, которое меняет корутина: сразу смотрим на часы, а если сейчас ночь —
    // ждём до пяти (delay) и прячем ряд. Ключ — день: в полночь блок запускается заново, и ряд появляется
    val showYesterday by produceState(HabitDay.showsYesterday(LocalTime.now()), state.today) {
        value = HabitDay.showsYesterday(LocalTime.now())
        if (value) {
            delay(Duration.between(LocalTime.now(), HabitDay.YESTERDAY_UNTIL).toMillis())
            value = false
        }
    }
    // Какое лекарство открыто в редакторе (id; 0 — новое); null — закрыт
    var editingMedication by rememberSaveable(stateSaver = MedicationTargetSaver) {
        mutableStateOf<MedicationTarget?>(null)
    }

    TodayContent(
        state = state,
        contentPadding = contentPadding,
        onOpenSettings = onOpenSettings,
        onOpenHabits = onOpenHabits,
        onOpenOverdue = { showOverdue = true },
        onToggle = viewModel::toggle,
        onCompleteOccurrence = viewModel::completeOccurrence,
        onToggleHabit = viewModel::toggleHabit,
        onToggleDose = viewModel::toggleDose,
        onOpenMedication = { editingMedication = MedicationTarget(it.id) },
        // Тап по повторению — открыть его правило в том же редакторе, что и задачи
        onEditRule = { rule -> editing = EditorTarget.forRule(rule, state.today) },
        onEdit = { editing = EditorTarget(it) },
        onSwipeTomorrow = { item -> viewModel.moveToTomorrow(item.asTask()) },
        // Шторка «Запланировать» работает с задачей; день повторения отдаём ей черновиком
        onSwipeSchedule = { item -> scheduling = item.asTask() },
        onAdd = { adding = true },
        onReorderDay = viewModel::reorderDay,
        showYesterday = showYesterday,
    )

    editing?.let { target ->
        TaskEditorSheet(
            target = target,
            lists = state.lists,
            today = state.today,
            onDismiss = { editing = null },
            onSave = viewModel::save,
            onDelete = viewModel::delete,
            onPause = viewModel::pauseRule,
            onResume = viewModel::resumeRule,
            goals = state.goals,
            // Открыли привычку — её статистика (у задач и правил-дел её нет: null)
            habitHistory = target.task.ruleId?.let { state.habitHistory[it] },
            // День повторения: «Всё повторение» открывает его правило в этом же редакторе
            rules = state.rules,
            onOpenRule = { rule -> editing = EditorTarget.forRule(rule, state.today) },
        )
    }
    // Окно «Добавить» — одно на все экраны (AddSheet): здесь заранее выбран сегодняшний день,
    // а «или взять из списков» ставит готовую задачу на сегодня
    if (adding) {
        AddSheet(
            draft = Task(title = "", date = state.today),
            lists = state.lists,
            today = state.today,
            onDismiss = { adding = false },
            // На «Сегодня» видны только сегодняшние задачи — остальным будет «Записано на … · Показать»
            isShown = { it.date == state.today },
            onOpenGoal = onOpenGoal,
            candidates = state.unscheduled,
            goalTitles = state.goalTitles,
            onPick = { viewModel.schedule(it, Slot(state.today)); adding = false },
        )
    }
    editingMedication?.let { target ->
        MedicationEditor(
            target = target,
            medications = state.medications,
            history = state.medicationHistory::get,
            today = state.today,
            onDismiss = { editingMedication = null },
            onSave = viewModel::saveMedication,
            onDelete = viewModel::deleteMedication,
            onPause = viewModel::pauseMedication,
            onResume = viewModel::resumeMedication,
        )
    }
    scheduling?.let { task ->
        ScheduleSheet(
            today = state.today,
            initial = task.date?.let { Slot(it, task.partOfDay, task.time) },
            onDismiss = { scheduling = null },
            onConfirm = { slot, reminder ->
                viewModel.schedule(task, slot, reminder); scheduling = null
            },
            // Только у дня повторения (черновик или уже перенесённый): «Пропустить этот раз»
            onSkip = if (task.isOccurrenceDay) ({
                viewModel.skipOccurrence(task); scheduling = null
            }) else null,
            // Напоминания у дней повторения — отдельный блок (в редакторе правила), здесь их нет
            withReminder = !task.isOccurrenceDay,
            initialReminder = task.reminder,
            // Шторка переносит только этот день; «Всё повторение» открывает правило целиком
            onEditAllDays = task.ruleId?.takeIf { task.isOccurrenceDay }?.let(state.rules::get)
                ?.let { rule ->
                    { scheduling = null; editing = EditorTarget.forRule(rule, state.today) }
                },
        )
    }
    if (showOverdue) {
        OverdueSheet(
            overdue = state.overdue,
            today = state.today,
            onDismiss = { showOverdue = false },
            onSchedule = viewModel::schedule,
            onReturnToList = viewModel::returnToList,
            onDone = viewModel::completeOverdue,
            onAllToToday = { viewModel.allOverdueToToday(); showOverdue = false },
            onAllBack = { viewModel.allOverdueBackToLists(); showOverdue = false },
            onNotNow = { viewModel.hideOverdueBannerForToday(); showOverdue = false },
        )
    }
}

/**
 * Рисующая часть экрана «Сегодня»: получает готовое состояние и сообщает о нажатиях наверх.
 *
 * Здесь нет ViewModel и шторок — только разметка. Поэтому этот экран можно показать
 * в превью Android Studio на выдуманных данных (см. `TodayPreviews.kt`), не запуская приложение.
 * Такое разделение называется «поднятие состояния» (state hoisting).
 *
 * @param showYesterday показать ряд «вчера:» со вчерашними привычками. Решает TodayScreen по часам
 *   (с полуночи до пяти утра), а здесь только рисуется — так превью может показать и ночной вид.
 */
@Composable
fun TodayContent(
    state: TodayUiState,
    contentPadding: PaddingValues,
    onOpenSettings: () -> Unit,
    onOpenHabits: () -> Unit,
    onOpenOverdue: () -> Unit,
    onToggle: (Task) -> Unit,
    onCompleteOccurrence: (Occurrence) -> Unit,
    onToggleHabit: (HabitDay) -> Unit,
    onToggleDose: (Dose) -> Unit,
    onOpenMedication: (Medication) -> Unit,
    onEditRule: (RecurrenceRule) -> Unit,
    onEdit: (Task) -> Unit,
    onSwipeTomorrow: (DayItem) -> Unit,
    onSwipeSchedule: (DayItem) -> Unit,
    onAdd: () -> Unit,
    onReorderDay: (ids: List<Long>) -> Unit,
    showYesterday: Boolean = false,
) {
    // ПЕРЕТАСКИВАНИЕ дел без времени (DragOrder.kt): в каждом разделе (утро, день, вечер, в любое время)
    // своя группа — дело переставляют внутри его части дня. Дела со временем идут по времени, дни повторений
    // (ещё не задачи) и сделанное — как есть. Новый порядок — в базу, когда отпустили
    val listState = rememberLazyListState()
    val dayGroups = DaySection.entries.associateWith { section ->
        rememberDragGroup(state.sections[section].orEmpty().filter { it.isMovable }, key = { it.key }) { order ->
            onReorderDay(order.mapNotNull { (it as? DayItem.TaskItem)?.task?.id })
        }
    }
    val reorderState = rememberDragState(listState, *dayGroups.values.toTypedArray())

    // Строка плана: и задачу, и день повторения можно смахнуть (сделанное — нет); рисует её общий DayItemRow
    @Composable
    fun PlanRow(item: DayItem, modifier: Modifier = Modifier) {
        SwipeablePlanRow(
            enabled = !item.isDone,
            onSwipeTomorrow = { onSwipeTomorrow(item) },
            onSwipeSchedule = { onSwipeSchedule(item) },
            modifier = modifier,
        ) {
            DayItemRow(
                item = item,
                lists = state.lists,
                goalTitles = state.goalTitles,
                onToggle = onToggle,
                onCompleteOccurrence = onCompleteOccurrence,
                onEdit = onEdit,
            )
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .padding(contentPadding)
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item { TodayHeader(state, onOpenSettings) }

            if (state.showOverdueBanner) {
                item { OverdueBanner(count = state.overdueCount, onClick = onOpenOverdue) }
            }

            // Ряд привычек — если они вообще есть, даже когда сегодня ни одной: тогда в нём только
            // «Все привычки», чтобы привычка, которая начнётся завтра, не потерялась.
            // Лекарства живут на том же экране — поэтому ряд есть и тогда, когда есть только лекарства
            if (state.hasHabits || state.hasMedications) {
                item(key = "habits") {
                    HabitPills(
                        state.habits,
                        withMedications = state.hasMedications,
                        onToggle = onToggleHabit,
                        onOpen = onEditRule,
                        onOpenAll = onOpenHabits,
                    )
                }
            }
            // Сразу после полуночи — ещё и вчерашние привычки: «вчера: Читать». Отметила — отмечено за вчера
            if (showYesterday && state.yesterdayHabits.isNotEmpty()) {
                item(key = "yesterday") {
                    YesterdayHabits(state.yesterdayHabits, onToggle = onToggleHabit, onOpen = onEditRule)
                }
            }

            // Приёмы лекарств на сегодня — над планом дня: их время важнее, чем «утро» у дел
            if (state.doses.isNotEmpty()) {
                item(key = "doses") {
                    DosesBlock(state.doses, onToggle = onToggleDose, onOpen = onOpenMedication)
                }
            }

            if (state.isEmpty) {
                item {
                    Text(
                        stringResource(R.string.today_empty),
                        color = PlannerTheme.paper.inkMuted,
                        modifier = Modifier.padding(top = 32.dp),
                    )
                }
            }

            DaySection.entries.forEach { section ->
                val sectionItems = state.sections[section].orEmpty()
                if (sectionItems.isNotEmpty()) {
                    item(key = "s_$section") { SectionLabel(stringResource(section.labelRes())) }
                    // Раздел — три части подряд: дела со временем, перетаскиваемые дела без времени, остальное
                    val group = dayGroups.getValue(section)
                    val first = sectionItems.indexOfFirst { it.isMovable }.takeIf { it >= 0 } ?: sectionItems.size
                    val before = sectionItems.take(first)
                    val after = sectionItems.drop(first).filterNot { it.isMovable }
                    items(before, key = { it.key }) { item -> PlanRow(item, Modifier.animateItem()) }
                    items(group.items, key = { it.key }) { item ->
                        DragItem(reorderState, group, item) { PlanRow(item) }
                    }
                    items(after, key = { it.key }) { item -> PlanRow(item, Modifier.animateItem()) }
                }
            }

            // Повторения на паузе: их дней нет в разделах, но открыть правило и нажать «Продолжить» нужно
            if (state.paused.isNotEmpty()) {
                item(key = "s_paused") { SectionLabel(stringResource(R.string.section_paused)) }
                items(state.paused, key = { "paused_${it.id}" }) { rule ->
                    // «⏸ Полив · на паузе до 20 октября» — бледнее обычного: сегодня его нет, но открыть,
                    // чтобы продолжить, можно
                    Recurrence.activePause(rule, state.today)?.let { pause ->
                        RuleRow(
                            rule = rule,
                            today = state.today,
                            subtitle = pausedText(pause),
                            onClick = { onEditRule(rule) },
                            faded = true,
                        )
                    }
                }
            }

            item { TomorrowPreview(state) }
        }

        FloatingActionButton(
            onClick = onAdd,
            containerColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        ) { Icon(Icons.Outlined.Add, stringResource(R.string.cd_add_task)) }
    }
}

/** Заголовок: «Четверг», ниже «24 сентября · 1 из 5», справа шестерёнка настроек. */
@Composable
private fun TodayHeader(state: TodayUiState, onOpenSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Column(
            Modifier
                .weight(1f)
                .padding(top = 8.dp)
        ) {
            Text(DateTexts.weekday(state.today), style = MaterialTheme.typography.headlineMedium)
            val progress = if (state.totalCount > 0) {
                " · " + stringResource(R.string.today_progress, state.doneCount, state.totalCount)
            } else ""
            Text(
                DateTexts.dayMonth(state.today) + progress,
                style = MaterialTheme.typography.bodyMedium,
                color = PlannerTheme.paper.inkMuted,
            )
        }
        IconButton(onClick = onOpenSettings) {
            Icon(
                Icons.Outlined.Settings,
                stringResource(R.string.cd_settings)
            )
        }
    }
}

/**
 * Привычки дня — ряд «таблеток» над планом. Тап — отметить или снять отметку,
 * долгое нажатие — открыть привычку (настроить, поставить на паузу).
 * В конце ряда — «Все привычки ›»: экран со всеми привычками, и с теми, которых сегодня нет.
 *
 * FlowRow — как Row, но не обрезает лишнее, а переносит на следующую строку, как слова в тексте.
 * Привычек может быть и две, и восемь — все будут видны, без прокрутки вбок.
 */
@Composable
private fun HabitPills(
    habits: List<HabitDay>,
    withMedications: Boolean,
    onToggle: (HabitDay) -> Unit,
    onOpen: (RecurrenceRule) -> Unit,
    onOpenAll: () -> Unit,
) {
    val openLabel = stringResource(R.string.habit_open)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 16.dp),
    ) {
        habits.forEach { habit ->
            HabitPill(
                title = habit.rule.title,
                done = habit.isDone,
                onClick = { onToggle(habit) },
                onLongClick = { onOpen(habit.rule) },
                onLongClickLabel = openLabel,
            )
        }
        // В конце ряда — вход на экран «Привычки»: все привычки, их статистика и паузы.
        // Есть лекарства — они на том же экране, и подпись говорит об этом: «Привычки и лекарства»
        TextButton(onClick = onOpenAll) {
            Text(stringResource(if (withMedications) R.string.habits_and_medications else R.string.habits_all))
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
        }
    }
}

/**
 * «вчера: [Читать] [✓ Вода]» — вчерашние привычки, сразу после полуночи (до пяти утра).
 * Те же «таблетки», что и сегодняшние: нажатие отмечает привычку за вчера, долгое — открывает её.
 * Отмеченные тоже видны (закрашенными) — так видно, что отметка встала, а не пропала куда-то.
 */
@Composable
private fun YesterdayHabits(
    habits: List<HabitDay>,
    onToggle: (HabitDay) -> Unit,
    onOpen: (RecurrenceRule) -> Unit,
) {
    val openLabel = stringResource(R.string.habit_open)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 8.dp),
    ) {
        Text(
            stringResource(R.string.habits_yesterday),
            color = PlannerTheme.paper.inkMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        habits.forEach { habit ->
            HabitPill(
                title = habit.rule.title,
                done = habit.isDone,
                onClick = { onToggle(habit) },
                onLongClick = { onOpen(habit.rule) },
                onLongClickLabel = openLabel,
            )
        }
    }
}

/**
 * Блок «лекарства»: приёмы на сегодня по времени — «9:00 Витамин D · 1 капсула · после еды».
 * Тап по квадратику — отметить приём (или снять отметку), тап по строке — открыть лекарство.
 * Принятые остаются на месте, только бледнеют: видно, что уже выпито, а что ещё нет.
 */
@Composable
private fun DosesBlock(
    doses: List<Dose>,
    onToggle: (Dose) -> Unit,
    onOpen: (Medication) -> Unit,
) {
    val description = stringResource(R.string.cd_mark_taken)
    Column {
        SectionLabel(stringResource(R.string.medications_section))
        doses.forEach { dose ->
            TaskRow(
                title = dose.medication.name,
                done = dose.isTaken,
                onToggle = { onToggle(dose) },
                onClick = { onOpen(dose.medication) },
                time = DateTexts.time(dose.time),
                subtitle = doseText(dose.medication),
                // Колокольчик — как у задач: о приёме напомнят (если он ещё не принят)
                reminder = dose.medication.remind && !dose.isTaken,
                toggleDescription = description,
            )
            // Пунктир под строкой — как у дел в плане дня
            DashedRule()
        }
    }
}

/** Одна строка «Незавершённое: N · Разобрать». Не растёт, сколько бы хвостов ни накопилось. */
@Composable
private fun OverdueBanner(count: Int, onClick: () -> Unit) {
    val paper = PlannerTheme.paper
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .background(paper.warningBg, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            pluralStringResource(R.plurals.overdue_banner, count, count),
            color = paper.warningInk,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.overdue_sort),
            color = paper.warningInk,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

/**
 * Строку дня можно смахнуть: влево — на завтра, вправо — выбрать дату.
 * Под строкой при смахивании видна подсказка, что произойдёт. Подходит и для задач,
 * и для дней повторений — что именно нарисовать, передают в [content].
 *
 * SwipeToDismissBox — стандартный компонент «смахни, чтобы убрать». Мы используем его
 * только как жест: сами строку не убираем — после переноса она исчезнет из «Сегодня»,
 * когда база пришлёт обновлённый список.
 *
 * Две ловушки этого компонента, из-за которых «Отменить» не срабатывало (задача возвращалась
 * и тут же снова уезжала на завтра):
 * 1. Состояние «строку смахнули» нельзя запоминать через rememberSaveable (так делает готовый
 *    rememberSwipeToDismissBoxState). LazyColumn хранит такое состояние строки по её ключу,
 *    даже когда строка ушла из списка. Строка исчезала раньше, чем успевала вернуться на место,
 *    — и после «Отменить» возвращалась уже «смахнутой», а значит, переносилась ещё раз.
 *    Поэтому — обычный remember: вернувшаяся строка начинает с чистого листа.
 * 2. Компонент вызывает onDismiss заново всякий раз, когда ему передают новую лямбду, а строка
 *    ещё не вернулась на место. Новая лямбда создаётся при каждой перерисовке, поэтому onDismiss
 *    — одна на всю жизнь строки, а свежие onSwipeTomorrow / onSwipeSchedule она берёт через
 *    rememberUpdatedState («всегда последняя версия значения, без перезапуска»).
 *
 * @param enabled можно ли смахивать: сделанное не переносим.
 */
@Composable
fun SwipeablePlanRow(
    enabled: Boolean,
    onSwipeTomorrow: () -> Unit,
    onSwipeSchedule: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val paper = PlannerTheme.paper
    // Порог «смахнула достаточно далеко» — стандартный. Читаем его здесь: внутри remember нельзя
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    val scope = rememberCoroutineScope()
    val currentOnTomorrow by rememberUpdatedState(onSwipeTomorrow)
    val currentOnSchedule by rememberUpdatedState(onSwipeSchedule)
    val onDismiss = remember(state, scope) {
        { value: SwipeToDismissBoxValue ->
            // Строку не убираем сами: задача уедет из списка, когда обновится база
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> currentOnTomorrow()
                SwipeToDismissBoxValue.StartToEnd -> currentOnSchedule()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            scope.launch { state.reset() }
            Unit
        }
    }
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = enabled,
        enableDismissFromEndToStart = enabled,
        onDismiss = onDismiss,
        backgroundContent = {
            val toTomorrow = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (toTomorrow) Arrangement.End else Arrangement.Start,
                modifier = Modifier
                    .fillMaxSize()
                    .background(paper.highlight)
                    .padding(horizontal = 16.dp),
            ) {
                Icon(
                    if (toTomorrow) Icons.AutoMirrored.Outlined.ArrowForward else Icons.Outlined.CalendarMonth,
                    null,
                    tint = paper.inkMuted,
                )
                Text(
                    stringResource(if (toTomorrow) R.string.day_tomorrow else R.string.schedule_title),
                    color = paper.inkMuted,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        },
    ) {
        // Фон бумаги под строкой — чтобы при смахивании подсказка не просвечивала сквозь текст
        Column(Modifier.background(paper.paper)) {
            content()
            DashedRule()
        }
    }
}

/** «→ Завтра: 3 задачи» и отдельно события со временем — чтобы вечером не пропустить утренний приём. */
@Composable
private fun TomorrowPreview(state: TodayUiState) {
    if (state.tomorrowCount == 0) return
    val paper = PlannerTheme.paper
    Column(Modifier.padding(top = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = paper.inkMuted)
            Text(
                pluralStringResource(
                    R.plurals.tomorrow_preview,
                    state.tomorrowCount,
                    state.tomorrowCount
                ),
                color = paper.inkMuted,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        state.tomorrowTimed.forEach { task ->
            Text(
                "${DateTexts.time(task.time!!)}  ${task.title}",
                color = paper.ink,
                modifier = Modifier.padding(start = 32.dp, top = 4.dp),
            )
        }
    }
}

/** Строка-подпись раздела из ресурсов (на языке телефона). */
fun DaySection.labelRes(): Int = when (this) {
    DaySection.MORNING -> R.string.part_morning
    DaySection.DAY -> R.string.part_day
    DaySection.EVENING -> R.string.part_evening
    DaySection.ANYTIME -> R.string.part_anytime
}
