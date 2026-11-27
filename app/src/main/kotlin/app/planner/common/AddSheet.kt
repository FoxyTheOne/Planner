package app.planner.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.planner.R
import app.planner.core.designsystem.component.DashedRule
import app.planner.core.designsystem.component.PaperChip
import app.planner.core.designsystem.component.SectionLabel
import app.planner.core.domain.model.Goal
import app.planner.core.domain.model.Medication
import app.planner.core.domain.model.Repeat
import app.planner.core.domain.model.Task
import app.planner.core.domain.model.TaskList
import app.planner.core.domain.repository.IGoalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/*
 * ОКНО «ДОБАВИТЬ» — одно на все экраны: «Сегодня», «Неделя», день, списки.
 *
 * Сверху вкладки: Задача · Повторение · Привычка · Лекарство · Цель. Открыла «+» — и сразу видно всё,
 * что умеет приложение, не надо искать, «где тут заводят лекарство». Экран решает только, что выбрано
 * заранее: на «Сегодня» — сегодняшний день, в неделе — нажатый день и час, в списке — этот список.
 *
 * Вкладка — это стартовые настройки, а не отдельный «ящик»: набранное название переходит с вкладки
 * на вкладку (title ниже). Поля под ним меняются, а выбранное заранее видно сразу и меняется одним нажатием.
 * Заметка и напоминание — под «Подробнее»: главное видно сразу, остальное — когда нужно.
 *
 * Внутри вкладок — те же редакторы, что открываются у уже записанного (задачи, лекарства, цели),
 * только в «режиме добавления» (TaskEditorSheetBody(addKind = …)). Так поле «Время» или «Курс»
 * выглядит и работает одинаково везде, и чинить его, если что, в одном месте.
 */

/** Вкладки окна «Добавить» — что именно добавляем. */
enum class AddKind { TASK, REPEAT, HABIT, MEDICATION, GOAL }

/**
 * ViewModel окна «Добавить». Своя, а не экрана: окно одно на пять экранов, и сохранять задачу,
 * лекарство или цель каждый экран по-своему не должен. hiltViewModel() внутри окна создаёт её
 * для того экрана, где окно открыли, — сама ViewModel от экрана ничего не знает.
 */
@HiltViewModel
class AddViewModel @Inject constructor(
    goalRepository: IGoalRepository,
    private val taskCommands: TaskCommands,
    private val medicationCommands: MedicationCommands,
    private val goalCommands: GoalCommands,
) : ViewModel() {

    /** Цели — для строки «Помогает цели» у новой привычки. */
    val goals: StateFlow<List<Goal>> = goalRepository.observeGoals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Задача, повторение или привычка. [isShown] — видно ли её на экране (см. TaskCommands.save). */
    fun saveTask(result: EditorResult, isShown: (Task) -> Boolean) =
        viewModelScope.launch { taskCommands.save(result, isShown) }

    fun saveMedication(medication: Medication) = viewModelScope.launch { medicationCommands.save(medication) }

    /** Новая цель; [onCreated] получает её id — экран сразу открывает цель, чтобы записать этапы и шаги. */
    fun createGoal(goal: Goal, onCreated: (Long) -> Unit) =
        viewModelScope.launch { onCreated(goalCommands.create(goal)) }
}

/**
 * Окно «Добавить».
 *
 * @param draft что выбрано заранее: день (и часть дня или время, если нажали на час недели)
 *   или список. Название пустое — его наберут.
 * @param candidates готовые задачи, которые можно поставить в этот день, — «или взять из списков»
 *   на вкладке «Задача». Пусто — блока нет (в самих списках брать из списков незачем).
 * @param goalTitles названия целей по id — для заголовков над шагами целей среди [candidates].
 * @param onPick нажали на готовую задачу из [candidates].
 * @param isShown видно ли записанную задачу на этом экране — если нет, внизу будет «Записано на … · Показать».
 * @param onOpenGoal открыть только что созданную цель.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSheet(
    draft: Task,
    lists: List<TaskList>,
    today: LocalDate,
    onDismiss: () -> Unit,
    isShown: (Task) -> Boolean,
    onOpenGoal: (Long) -> Unit,
    candidates: List<Task> = emptyList(),
    goalTitles: Map<Long, String> = emptyMap(),
    onPick: (Task) -> Unit = {},
    viewModel: AddViewModel = hiltViewModel(),
) {
    val goals by viewModel.goals.collectAsStateWithLifecycle()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        AddSheetBody(
            draft = draft,
            lists = lists,
            today = today,
            goals = goals,
            candidates = candidates,
            goalTitles = goalTitles,
            onPick = onPick,
            // Сохранили — окно закрывается. Задача не на этом экране — TaskCommands скажет, куда записалась
            onSaveTask = { viewModel.saveTask(it, isShown); onDismiss() },
            onSaveMedication = { viewModel.saveMedication(it); onDismiss() },
            onSaveGoal = { goal -> viewModel.createGoal(goal, onCreated = onOpenGoal); onDismiss() },
        )
    }
}

/**
 * Содержимое окна без выезжающей рамки — чтобы его можно было показать в превью.
 *
 * @param initialKind с какой вкладки открыть (в приложении — «Задача»; превью показывает и другие).
 */
@Composable
fun AddSheetBody(
    draft: Task,
    lists: List<TaskList>,
    today: LocalDate,
    goals: List<Goal>,
    candidates: List<Task>,
    goalTitles: Map<Long, String>,
    onPick: (Task) -> Unit,
    onSaveTask: (EditorResult) -> Unit,
    onSaveMedication: (Medication) -> Unit,
    onSaveGoal: (Goal) -> Unit,
    initialKind: AddKind = AddKind.TASK,
) {
    var kind by rememberSaveable { mutableStateOf(initialKind) }
    // Набранное название — здесь, а не в редакторах: оно переходит с вкладки на вкладку
    var title by rememberSaveable { mutableStateOf(draft.title) }

    Column {
        Text(
            stringResource(R.string.add_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        KindTabs(kind, onSelect = { kind = it })

        // key(kind) — сменили вкладку, и редактор начинается заново: с набранным названием
        // и значениями этой вкладки. Без key он помнил бы поля прошлой вкладки (rememberSaveable)
        key(kind) {
            when (kind) {
                AddKind.TASK, AddKind.REPEAT, AddKind.HABIT -> TaskEditorSheetBody(
                    initial = draft.copy(title = title),
                    lists = lists,
                    today = today,
                    onSave = onSaveTask,
                    // Повторение и привычка — сразу «каждый день»: видно, что выбрано, поменять — одно нажатие
                    initialRepeat = if (kind == AddKind.TASK) null else Repeat.Daily,
                    initialHabit = kind == AddKind.HABIT,
                    goals = goals,
                    addKind = kind,
                    onTitleChange = { title = it },
                )

                AddKind.MEDICATION -> MedicationEditorBody(
                    initial = null,
                    today = today,
                    onSave = onSaveMedication,
                    newName = title,
                    onNameChange = { title = it },
                )

                AddKind.GOAL -> GoalEditorSheetBody(
                    initial = Goal(title = title),
                    today = today,
                    onSave = onSaveGoal,
                    showTitle = false,
                    onTitleChange = { title = it },
                )
            }
        }

        // «Или взять из списков» — только у задачи: то же поле и для поиска. Пока печатаешь, остаются
        // только подходящие («плит» → «Купить плитку»); ничего не подошло — блок прячется: значит, это новое
        if (kind == AddKind.TASK) {
            val query = title.trim()
            val filtered = candidates.filter { query.isEmpty() || it.title.contains(query, ignoreCase = true) }
            if (filtered.isNotEmpty()) {
                SectionLabel(
                    stringResource(R.string.pick_from_lists),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                CandidateList(filtered, lists, goalTitles, onPick)
            }
        }
    }
}

/**
 * Вкладки — ряд «таблеток», как выбор дня или списка в редакторе. FlowRow переносит то, что не влезло,
 * на вторую строку (а не прячет за край экрана): на русском или с крупным шрифтом все пять в одну
 * строку не помещаются, а видно должно быть все сразу — в этом и смысл окна.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun KindTabs(selected: AddKind, onSelect: (AddKind) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        AddKind.entries.forEach { kind ->
            PaperChip(stringResource(kind.labelRes()), selected = kind == selected, onClick = { onSelect(kind) })
        }
    }
}

private fun AddKind.labelRes(): Int = when (this) {
    AddKind.TASK -> R.string.add_kind_task
    AddKind.REPEAT -> R.string.add_kind_repeat
    AddKind.HABIT -> R.string.add_kind_habit
    AddKind.MEDICATION -> R.string.add_kind_medication
    AddKind.GOAL -> R.string.add_kind_goal
}

/**
 * Готовые задачи по группам: задачи — под своим списком, шаги целей — под своей целью
 * (у шага списка нет: без этого он попал бы под «Без списка»). Ключ группы — строка,
 * чтобы id списка и id цели не путались: «list_3» и «goal_3» — разные группы.
 */
@Composable
private fun CandidateList(
    tasks: List<Task>,
    lists: List<TaskList>,
    goalTitles: Map<Long, String>,
    onPick: (Task) -> Unit,
) {
    val groups = tasks
        .groupBy { task -> task.goalId?.let { "goal_$it" } ?: "list_${task.listId}" }
        .entries
        .sortedBy { it.key.startsWith("goal_") } // сначала списки, потом цели
    val listsById = lists.associateBy { it.id }
    LazyColumn(
        Modifier
            .heightIn(max = 420.dp)
            .padding(horizontal = 20.dp)
    ) {
        groups.forEach { (key, groupTasks) ->
            item(key = "h$key") {
                val first = groupTasks.first()
                val goalTitle = first.goalId?.let(goalTitles::get)
                val list = first.listId?.let(listsById::get)
                SectionLabel(
                    when {
                        goalTitle != null -> stringResource(R.string.pick_goal_section, goalTitle)
                        list != null -> listName(list)
                        else -> stringResource(R.string.list_inbox)
                    },
                )
            }
            items(groupTasks, key = { it.id }) { task ->
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(task) }
                            .padding(vertical = 12.dp),
                    ) { Text(task.title, style = MaterialTheme.typography.bodyLarge) }
                    DashedRule()
                }
            }
        }
    }
}
