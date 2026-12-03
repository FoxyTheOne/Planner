package app.planner.common

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.planner.R
import app.planner.core.designsystem.theme.PlannerTheme
import app.planner.core.domain.model.Goal
import app.planner.core.domain.model.Pause
import app.planner.core.domain.model.RecurrenceRule
import app.planner.core.domain.model.Repeat
import app.planner.core.domain.model.Slot
import app.planner.core.domain.model.Task
import app.planner.core.domain.model.TaskList
import app.planner.core.domain.recurrence.HabitHistory
import app.planner.core.domain.reminder.Reminders
import java.time.LocalDate
import java.time.MonthDay

/**
 * Шторка создания и редактирования задачи.
 *
 * Сверху — в каком списке будет задача. По умолчанию выбран список, из которого открыли
 * шторку (или «Без списка»). В том же меню «Новый список»: можно завести список прямо сейчас,
 * не закрывая окно, — он создастся вместе с задачей.
 * Ниже — название, заметка и дата. Новая задача может сразу получить дату
 * (добавили из «Сегодня» или из слота недели) или остаться в списке без даты.
 *
 * Строка «↻» внизу — повторение. Выбрали «по средам» — при сохранении получится не задача,
 * а правило повторения (см. TaskCommands.save). Тот же редактор открывается и для правки
 * уже существующего повторения: тогда в [initial] черновик из правила (у него id = 0, а ruleId —
 * id правила), а в [initialRepeat] — как часто оно повторяется.
 *
 * У повторения есть ещё переключатель «Привычка»: тогда оно будет «таблеткой» над планом дня,
 * а не строкой (см. RecurrenceRule.isHabit). Для правки привычки [initialHabit] = true,
 * а под переключателем — её мягкая статистика за 30 дней ([habitHistory], если её передали).
 *
 * @param onSave получает всё, что ввели, одним объектом [EditorResult].
 * @param goals все цели — для строки «Помогает цели» у привычки; [initialHabitGoalId] — с какой целью
 *   привычка уже связана (null — ни с какой).
 * @param onEditAllDays, [onStopRepeat], [onPauseRepeat] — только у одного дня повторения (и у «следующего
 *   раза» повторения «после выполнения»): открыть всё повторение, закончить его, поставить на паузу.
 *   Если они есть, «Удалить» сначала спрашивает: только этот раз, больше не повторять или пауза.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
    initial: Task,
    lists: List<TaskList>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (EditorResult) -> Unit,
    onDelete: ((Task) -> Unit)? = null,
    initialRepeat: Repeat? = null,
    pause: Pause? = null,
    onPause: ((until: LocalDate?) -> Unit)? = null,
    onResume: (() -> Unit)? = null,
    rulePauses: List<Pause> = emptyList(),
    initialHabit: Boolean = false,
    habitHistory: HabitHistory? = null,
    goals: List<Goal> = emptyList(),
    initialHabitGoalId: Long? = null,
    initialPrepDays: Int? = null,
    onEditAllDays: (() -> Unit)? = null,
    onStopRepeat: (() -> Unit)? = null,
    onPauseRepeat: ((until: LocalDate?) -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        TaskEditorSheetBody(
            initial = initial,
            lists = lists,
            today = today,
            onSave = onSave,
            onDelete = onDelete,
            initialRepeat = initialRepeat,
            pause = pause,
            onPause = onPause,
            onResume = onResume,
            rulePauses = rulePauses,
            initialHabit = initialHabit,
            habitHistory = habitHistory,
            goals = goals,
            initialHabitGoalId = initialHabitGoalId,
            initialPrepDays = initialPrepDays,
            onEditAllDays = onEditAllDays,
            onStopRepeat = onStopRepeat,
            onPauseRepeat = onPauseRepeat,
        )
    }
}

/**
 * Редактор для того, что открыто на экране ([EditorTarget]): задачи или правила повторения.
 *
 * Это ПЕРЕГРУЗКА — вторая функция с тем же именем, но другими параметрами. Kotlin выбирает
 * нужную по тому, что передали: `target = …` — эту, `initial = …` — основную выше.
 * Сама она ничего не рисует: раскладывает [target] по параметрам основной функции.
 * Раньше это делал каждый экран (Сегодня, Неделя, День) — три одинаковых куска по 20 строк.
 *
 * Ещё она сама закрывает шторку после любого действия (сохранить, удалить, пауза):
 * экранам больше не нужно писать `{ viewModel.save(it); editing = null }` — хватает `viewModel::save`.
 *
 * @param onPause и [onResume] получают id правила. Кнопки паузы показываются только у правила
 *   (черновик правила, см. Task.isRuleDraft): у обычной задачи и у дня повторения паузы нет.
 * @param habitHistory статистика, если открыта привычка. Её считает ViewModel экрана, а не шторка:
 *   нужны отметки из базы, а шторка с базой не работает.
 * @param goals все цели — для строки «Помогает цели» у привычки (выбрать можно из тех, что в работе).
 * @param rules правила повторений по id и [onOpenRule] — для строки «Всё повторение» у дня повторения:
 *   по ruleId дня находим его правило и открываем уже его. Экраны без дней повторений их не передают.
 */
@Composable
fun TaskEditorSheet(
    target: EditorTarget,
    lists: List<TaskList>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (EditorResult) -> Unit,
    onDelete: (Task) -> Unit,
    onPause: (ruleId: Long, until: LocalDate?) -> Unit,
    onResume: (ruleId: Long) -> Unit,
    habitHistory: HabitHistory? = null,
    goals: List<Goal> = emptyList(),
    rules: Map<Long, RecurrenceRule> = emptyMap(),
    onOpenRule: (RecurrenceRule) -> Unit = {},
) {
    // Открыт один день повторения — по его ruleId находим правило, чтобы дать «Всё повторение»
    // У «следующего раза» повторения «после выполнения» — тоже: его повторение (afterRuleId)
    val ruleOfDay = (target.task.ruleId?.takeIf { target.task.isOccurrenceDay } ?: target.task.afterRuleId)
        ?.let(rules::get)
    // Открыто правило повторения (черновик: id = 0 и ruleId) — у него есть пауза
    val ruleId = target.task.ruleId.takeIf { target.task.isRuleDraft }
    // key(target): открыли другое (например, из дня повторения перешли к правилу) — редактор
    // начинается заново. Без key поля помнили бы старое: rememberSaveable берёт initial только в первый раз
    key(target) {
        TaskEditorSheet(
            initial = target.task,
            lists = lists,
            today = today,
            onDismiss = onDismiss,
            onSave = { onSave(it); onDismiss() },
            onDelete = { onDelete(it); onDismiss() },
            initialRepeat = target.repeat,
            pause = target.pause,
            // ?.let: нет правила (ruleId == null) — нет и обработчика (null), и строки паузы не будет
            onPause = ruleId?.let { id -> { until -> onPause(id, until); onDismiss() } },
            onResume = ruleId?.let { id -> { onResume(id); onDismiss() } },
            rulePauses = target.pauses,
            initialHabit = target.isHabit,
            habitHistory = habitHistory,
            goals = goals,
            initialHabitGoalId = target.habitGoalId,
            initialPrepDays = target.prepDays,
            onEditAllDays = ruleOfDay?.let { rule -> { onOpenRule(rule) } },
            // «Больше не повторять» — то же, что «Удалить» в редакторе всего повторения: туда приходит
            // черновик правила (EditorTarget.forRule), и TaskCommands.delete удаляет правило целиком.
            // Так экранам не нужен ещё один обработчик — хватает уже переданного onDelete
            onStopRepeat = ruleOfDay?.let { rule -> { onDelete(EditorTarget.forRule(rule, today).task); onDismiss() } },
            onPauseRepeat = ruleOfDay?.let { rule -> { until -> onPause(rule.id, until); onDismiss() } },
        )
    }
}

/**
 * Содержимое шторки без выезжающей рамки ModalBottomSheet.
 * Вынесено отдельно, чтобы его можно было показать в превью Android Studio:
 * сама шторка — всплывающее окно, а такие окна обычное превью не рисует.
 *
 * @param addKind редактор встроен в окно «Добавить» (AddSheet) и открыт на этой вкладке. Тогда он короче:
 *   - заметка и напоминание — под «Подробнее» (главное видно сразу, остальное — по нажатию);
 *   - строку повторения и переключатель «Привычка» заменяют вкладки: на «Задаче» повторения нет,
 *     на «Повторении» и «Привычке» оно есть всегда (убрать ✕ нельзя — для этого есть вкладка «Задача»).
 *   null — обычный редактор (открыли уже записанное).
 * @param onTitleChange сообщает набранное название наружу — окну «Добавить», чтобы при смене вкладки
 *   оно не потерялось.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheetBody(
    initial: Task,
    lists: List<TaskList>,
    today: LocalDate,
    onSave: (EditorResult) -> Unit,
    onDelete: ((Task) -> Unit)? = null,
    initialRepeat: Repeat? = null,
    pause: Pause? = null,
    onPause: ((until: LocalDate?) -> Unit)? = null,
    onResume: (() -> Unit)? = null,
    rulePauses: List<Pause> = emptyList(),
    initialHabit: Boolean = false,
    habitHistory: HabitHistory? = null,
    goals: List<Goal> = emptyList(),
    initialHabitGoalId: Long? = null,
    initialPrepDays: Int? = null,
    onEditAllDays: (() -> Unit)? = null,
    onStopRepeat: (() -> Unit)? = null,
    onPauseRepeat: ((until: LocalDate?) -> Unit)? = null,
    addKind: AddKind? = null,
    onTitleChange: (String) -> Unit = {},
) {
    // Новое — не задача из базы (id = 0), не правка уже существующего повторения (ruleId) и не день
    // повторения, ещё не ставший задачей (у него тоже id = 0, но он уже есть: «Сохранить», а не «Добавить»)
    val isNew = initial.id == 0L && !initial.isRuleDraft && !initial.isOccurrenceDraft
    // Состояние шторки: то, что человек вводит, пока не нажал «Сохранить».
    // mutableStateOf — «коробка» со значением; когда в неё кладут новое, Compose перерисовывает тех, кто её читал.
    // remember — сохранить коробку между перерисовками (иначе при каждой букве она создавалась бы
    //   заново со значением initial.title, и текст в поле «откатывался» бы).
    // rememberSaveable — то же, что remember, но значение переживает и поворот экрана
    //   (Android пересоздаёт окно, и обычный remember всё бы забыл). Свои классы (Slot) он
    //   сохранять не умеет — для них указываем stateSaver из Savers.kt.
    // by — читать и писать значение как обычную переменную, без `.value` (titleField, note и все ниже).
    // Название — TextFieldValue: это текст вместе с положением курсора. Курсор сразу в конце —
    // в окне «Добавить» название переходит с вкладки на вкладку, и печатать продолжают с того же места.
    // TextFieldValue.Saver — готовый «упаковщик» для rememberSaveable (переживёт поворот экрана)
    var titleField by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial.title, TextRange(initial.title.length)))
    }
    val title = titleField.text
    var note by rememberSaveable { mutableStateOf(initial.note) }
    var listId by rememberSaveable { mutableStateOf(initial.listId) }
    // null — выбран существующий список; строка (даже пустая) — пользователь создаёт новый
    var newListName by rememberSaveable { mutableStateOf<String?>(null) }
    var slot by rememberSaveable(stateSaver = SlotSaver) {
        mutableStateOf(initial.date?.let {
            Slot(
                it,
                initial.partOfDay,
                initial.time
            )
        })
    }
    var repeat by rememberSaveable(stateSaver = RepeatSaver) { mutableStateOf(initialRepeat) }
    var showRepeat by rememberSaveable { mutableStateOf(false) }
    var isHabit by rememberSaveable { mutableStateOf(initialHabit) }
    var habitGoalId by rememberSaveable { mutableStateOf(initialHabitGoalId) }
    // За сколько дней готовиться к дню «раз в год»; null — без подготовки
    var prepDays by rememberSaveable { mutableStateOf(initialPrepDays) }
    // Напоминание, как его выбрали. Если потом поменяли дату или время, «подходящее» считает
    // Reminders.fitting: например, убрали время — «за 30 минут» больше не от чего считать
    var reminder by rememberSaveable(stateSaver = ReminderSaver) { mutableStateOf(initial.reminder) }
    var showPause by rememberSaveable { mutableStateOf(false) }
    // Раскрыто ли «Подробнее» (только в окне «Добавить»: в обычном редакторе видно всё сразу)
    var showDetails by rememberSaveable { mutableStateOf(false) }
    val details = addKind == null || showDetails
    // FocusRequester — «пульт» для поля ввода: позволяет из кода поставить в него курсор.
    // Его сохранять не нужно (и нельзя): после поворота поле создаётся заново, и пульт — тоже
    val focus = remember { FocusRequester() }
    val newListFocus = remember { FocusRequester() }
    val creatingList = newListName != null
    var listMenuOpen by rememberSaveable { mutableStateOf(false) }

    // Сохранить можно, когда есть название задачи и, если создаётся список, — его название
    val canSave = title.isNotBlank() && newListName?.isNotBlank() != false

    // Открыт вопрос «Только этот раз или все дни?» (см. requestSave)
    var askScope by rememberSaveable { mutableStateOf(false) }
    // Открыт вопрос «Удалить только этот раз, больше не повторять или пауза?» (у дня повторения)
    var askDelete by rememberSaveable { mutableStateOf(false) }
    // Пауза из редактора всего повторения (onPause) или из вопроса при удалении дня (onPauseRepeat) —
    // шторка выбора срока одна и та же, разница только в том, кому передать ответ
    val pauseAction = onPause ?: onPauseRepeat

    // Уже сохранили — второй раз не сохраняем. Так бывает: Enter на клавиатуре срабатывает и как символ,
    // и как «Готово»; или по «Добавить» быстро нажали дважды. Без этого получились бы две одинаковые задачи
    var saved by remember { mutableStateOf(false) }

    fun save(allDays: Boolean) {
        if (!canSave || saved) return
        saved = true
        onSave(
            EditorResult(
                task = initial.copy(
                    title = title.trim(),
                    note = note.trim(),
                    listId = if (newListName != null) null else listId,
                    date = slot?.date,
                    partOfDay = slot?.partOfDay,
                    time = slot?.time,
                    // Подходящее напоминание (см. Reminders.fitting). У повторения без даты день —
                    // сегодня: с него оно и начинается, значит, напоминать есть о чём
                    reminder = Reminders.fitting(
                        reminder,
                        slot?.date ?: today.takeIf { repeat != null },
                        slot?.time,
                    ),
                ),
                newListName = newListName?.trim(),
                repeat = repeat,
                // Переключатель мог остаться включённым, а повторение потом убрали ✕ — тогда это просто задача
                isHabit = isHabit && repeat != null,
                // Цель — только у привычки: выключили «Привычка» или убрали повторение — связь не сохраняем
                habitGoalId = habitGoalId.takeIf { isHabit && repeat != null },
                applyToAllDays = allDays,
                // Подготовка — только у «раз в год»: сменили повторение на другое — её нет
                prepDays = prepDays.takeIf { repeat is Repeat.Yearly },
            ),
        )
    }

    /**
     * «Сохранить». У одного дня повторения, если поменяли то, что общее для всех дней, —
     * название или время, — сначала спрашиваем, к чему это относится. Так делают календари:
     * правка одного раза не должна молча менять всё, и наоборот.
     * Перенос на другую дату не спрашиваем: это и так «только этот раз».
     */
    fun requestSave() {
        if (!canSave) return
        val sharedChanged = title.trim() != initial.title ||
                slot?.time != initial.time || slot?.partOfDay != initial.partOfDay
        if (onEditAllDays != null && sharedChanged) askScope = true else save(allDays = false)
    }

    Column(
        Modifier
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .imePadding()
            // С клавиатурой шторка может не поместиться (особенно в окне «Добавить» с вкладками) — тогда её листают
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
    ) {
        // --- Один день повторения: сразу сверху видно, что меняется только он, и в один тап —
        // всё повторение. Тот же вид, что в шторке «Запланировать» (OccurrenceHeader) ---
        if (onEditAllDays != null) {
            OccurrenceHeader(onOpenRepeat = onEditAllDays)
        }
        // --- Список: первым делом видно, куда попадёт задача.
        // Выпадающее меню, а не ряд кнопок: так удобно и при 3 списках, и при 50 ---
        // Шаг цели живёт в своей цели, а не в списке — выбирать список ему не нужно.
        // Привычке тоже: привычки живут на своём экране «Привычки», а не в списках.
        // Выключили «Привычка» — строка списка вернётся, и выбранный раньше список вместе с ней
        if (!initial.isGoalStep && !(isHabit && repeat != null)) {
            val selectedList =
                lists.firstOrNull { it.id == listId } ?: lists.firstOrNull { it.isInbox }
            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { listMenuOpen = true }
                        .padding(vertical = 6.dp),
                ) {
                    Icon(Icons.Outlined.Inbox, null, tint = PlannerTheme.paper.inkMuted)
                    Text(
                        stringResource(R.string.task_list) + ":",
                        color = PlannerTheme.paper.inkMuted,
                        modifier = Modifier.padding(start = 12.dp, end = 8.dp),
                    )
                    Text(
                        text = if (creatingList) stringResource(R.string.list_new) else selectedList?.let {
                            listName(
                                it
                            )
                        }.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Outlined.ArrowDropDown,
                        stringResource(R.string.cd_choose_list),
                        tint = PlannerTheme.paper.inkMuted
                    )
                }
                // DropdownMenu появляется поверх экрана под строкой; heightIn ограничивает высоту — дальше прокрутка
                DropdownMenu(
                    expanded = listMenuOpen,
                    onDismissRequest = { listMenuOpen = false },
                    modifier = Modifier.heightIn(max = 360.dp),
                ) {
                    lists.forEach { list ->
                        DropdownMenuItem(
                            text = { Text(listName(list)) },
                            leadingIcon = { ListColorDot(list) },
                            onClick = {
                                listId = list.id; newListName = null; listMenuOpen = false
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.list_new)) },
                        leadingIcon = { Icon(Icons.Outlined.Add, null) },
                        onClick = { newListName = newListName ?: ""; listMenuOpen = false },
                    )
                }
            }
            if (newListName != null) {
                OutlinedTextField(
                    value = newListName.orEmpty(),
                    onValueChange = { newListName = it },
                    label = { Text(stringResource(R.string.list_name_label)) },
                    placeholder = { Text(stringResource(R.string.list_name_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .focusRequester(newListFocus),
                )
            }
        }
        // Нажали «+ Новый список» — курсор сразу в поле названия списка,
        // иначе текст по привычке уйдёт в название задачи
        LaunchedEffect(creatingList) { if (creatingList) newListFocus.requestFocus() }

        // --- Сама задача ---
        OutlinedTextField(
            value = titleField,
            onValueChange = { value ->
                // Название — одна мысль, без переносов строки. Enter на внешней клавиатуре (или в конце
                // вставленного текста) — это «Готово»; переносы внутри вставленного текста — пробелы
                val pressedEnter = value.text.endsWith("\n") && value.text.count { it == '\n' } == 1
                val clean = value.text.trimEnd('\n').replace('\n', ' ')
                titleField = if (clean == value.text) value else TextFieldValue(clean, TextRange(clean.length))
                onTitleChange(clean)
                if (pressedEnter) requestSave()
            },
            placeholder = { Text(stringResource(R.string.task_title_hint)) },
            textStyle = MaterialTheme.typography.titleMedium,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { requestSave() }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .focusRequester(focus),
        )
        // Заметка — сразу в обычном редакторе, а в окне «Добавить» — после «Подробнее»
        if (details) {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = { Text(stringResource(R.string.task_note_hint)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }

        // --- День, Время, Напомнить, Повторять (см. DayTimeRows.kt). Пока ничего не выбрано — строка
        // выглядит как кнопка-действие («Запланировать» цветом кнопок); выбрали — видно значение и ✕ ---
        val current = slot
        // У повторения день — это день, с которого оно начинается: «С сегодня», «С 2 октября»
        val dayText = when {
            current != null && repeat != null -> startText(current.date, today)
            current != null -> dayText(current.date, today)
            repeat != null -> startText(today, today)
            else -> null
        }
        DayRow(
            value = dayText,
            date = current?.date,
            today = today,
            // Поменяли день — часть дня и время остаются: «утро» переезжает вместе с задачей
            onPick = { day ->
                slot = Slot(day, current?.partOfDay, current?.time)
                // «Раз в год» идёт за днём: выбрали 15 марта — и повторяется каждый год 15 марта
                if (repeat is Repeat.Yearly) repeat = Repeat.Yearly(MonthDay.from(day))
            },
            // Убрать можно только выбранный день; «С сегодня» у повторения без даты — не выбор, а подсказка
            onClear = if (current != null) ({
                slot = null
                // Без даты повторение начинается сегодня — значит, и «раз в год» теперь сегодня
                if (repeat is Repeat.Yearly) repeat = Repeat.Yearly(MonthDay.from(today))
            }) else null,
            modifier = Modifier.padding(top = 12.dp),
        )
        // Время — когда есть день. У повторения день есть всегда: без даты оно начинается сегодня
        if (current != null || repeat != null) {
            TimeRow(
                partOfDay = current?.partOfDay,
                time = current?.time,
                onChange = { part, time -> slot = Slot(current?.date ?: today, part, time) },
            )
        }
        // --- Напомнить: у задачи с датой (без даты напоминать не о чем) и у повторения —
        // тогда напоминание о каждом его дне (у повторения день есть всегда: без даты — с сегодня) ---
        if ((current != null || repeat != null) && details) {
            ReminderRow(
                reminder = Reminders.fitting(reminder, current?.date ?: today, current?.time),
                timed = current?.time != null,
                onChange = { reminder = it },
            )
        }
        // У дня повторения (отмечен, перенесён) своего повторения нет — оно у правила.
        // Иначе «Сделать повторяющейся» создало бы новое правило из одного дня старого.
        // У шага цели тоже нет: шаг делают один раз (а то, что повторяется, — это привычка цели)
        // И у «следующего раза» повторения «после выполнения»: оно уже есть — у его правила
        // В окне «Добавить» на вкладке «Задача» строки повторения нет: повторение — своя вкладка
        if (!initial.isOccurrenceDay && !initial.isGoalStep && initial.afterRuleId == null && addKind != AddKind.TASK) {
            EditorActionRow(
                icon = Icons.Outlined.Repeat,
                value = repeat?.let { repeatSummary(it) },
                action = stringResource(R.string.repeat_add),
                onClick = { showRepeat = true },
                // На вкладках «Повторение» и «Привычка» убрать повторение нельзя: без него это уже «Задача»
                onClear = if (addKind == null) ({ repeat = null }) else null,
                clearDescription = stringResource(R.string.cd_clear_repeat),
            )
            // Привычка — только у повторения: у разовой задачи «таблетки» не бывает
            // «Раз в год» — можно подготовиться заранее: задача за месяц, 2 недели или неделю до дня
            if (repeat is Repeat.Yearly) {
                PrepRow(days = prepDays, onChange = { prepDays = it })
            }
            // «После выполнения» привычкой не бывает: у привычки «таблетка» по дням, а у него одна задача
            if (repeat != null && repeat !is Repeat.AfterDone) {
                // В окне «Добавить» привычка это или нет, решает вкладка — переключатель не нужен
                if (addKind == null) HabitSwitchRow(checked = isHabit, onCheckedChange = { isHabit = it })
                // «Помогает цели» — только у привычки, и только если есть цели (или связь уже есть)
                if (isHabit && (goals.any { !it.isAchieved } || habitGoalId != null)) {
                    HabitGoalRow(
                        goals = goals,
                        goalId = habitGoalId,
                        onChange = { habitGoalId = it })
                }
                // Статистика есть только у уже сохранённой привычки; выключили переключатель — прячем
                if (isHabit && habitHistory != null) {
                    HabitHistoryView(
                        habitHistory,
                        Modifier.padding(
                            start = 36.dp,
                            bottom = 8.dp
                        ), // под текстом, а не под значком
                    )
                }
            }
        }
        // --- «Подробнее»: в окне «Добавить» заметка и напоминание спрятаны, чтобы главное было видно сразу.
        // Нажали — они появляются на своих местах (заметка под названием, напоминание под временем) ---
        if (!details) {
            TextButton(onClick = { showDetails = true }, modifier = Modifier.padding(top = 4.dp)) {
                Icon(Icons.Outlined.ExpandMore, null, Modifier.padding(end = 6.dp))
                Text(stringResource(R.string.add_more_details))
            }
        }
        // --- Пауза: только у уже сохранённого повторения (onPause передают, когда открыто правило) ---
        if (onPause != null) {
            if (pause == null) {
                EditorActionRow(
                    icon = Icons.Outlined.PauseCircle,
                    value = null,
                    action = stringResource(R.string.pause_action),
                    onClick = { showPause = true },
                    onClear = null,
                    clearDescription = "",
                )
            } else {
                PausedRow(pause = pause, onResume = { onResume?.invoke() })
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp),
        ) {
            if (!isNew && onDelete != null) {
                // У дня повторения «удалить» неоднозначно — сначала спрашиваем (askDelete), у остального — сразу
                TextButton(onClick = { if (onStopRepeat != null) askDelete = true else onDelete(initial) }) {
                    Icon(Icons.Outlined.Delete, null)
                    Text(
                        stringResource(R.string.action_delete),
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
            Row(Modifier.weight(1f)) {}
            Button(onClick = ::requestSave, enabled = canSave) {
                Text(stringResource(if (isNew) R.string.action_add else R.string.action_save))
            }
        }
    }

    if (isNew) LaunchedEffect(Unit) { focus.requestFocus() }

    // «Только этот раз или все дни?» — после «Сохранить» у одного дня повторения (см. requestSave).
    // Закрыли окно, не выбрав, — ничего не сохраняем, редактор остаётся открытым
    if (askScope) {
        AlertDialog(
            onDismissRequest = { askScope = false },
            title = { Text(stringResource(R.string.occurrence_scope_title)) },
            text = { Text(stringResource(R.string.occurrence_scope_text, title.trim())) },
            confirmButton = {
                TextButton(onClick = { askScope = false; save(allDays = true) }) {
                    Text(stringResource(R.string.occurrence_all_days))
                }
            },
            dismissButton = {
                TextButton(onClick = { askScope = false; save(allDays = false) }) {
                    Text(stringResource(R.string.occurrence_only_this))
                }
            },
        )
    }

    // «Удалить» у одного дня повторения: что именно убрать. Варианты — столбиком: в ряд три длинные
    // кнопки не помещаются. «Пауза…» — тут же: часто «удалить» на самом деле значит «пока не надо»
    if (askDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(stringResource(R.string.occurrence_delete_title, initial.title)) },
            text = {
                Column {
                    Text(stringResource(R.string.occurrence_delete_text))
                    Column(Modifier.padding(top = 12.dp)) {
                        TextButton(onClick = { askDelete = false; onDelete(initial) }) {
                            Text(stringResource(R.string.occurrence_only_this))
                        }
                        TextButton(onClick = { askDelete = false; onStopRepeat?.invoke() }) {
                            Text(stringResource(R.string.occurrence_stop))
                        }
                        if (onPauseRepeat != null) {
                            TextButton(onClick = { askDelete = false; showPause = true }) {
                                Text(stringResource(R.string.occurrence_pause))
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { askDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (showPause && pauseAction != null) {
        PauseSheet(
            today = today,
            onDismiss = { showPause = false },
            onPause = { until -> showPause = false; pauseAction(until) },
        )
    }
    if (showRepeat) {
        RepeatSheet(
            initial = repeat,
            today = today,
            // «Раз в год» — в день из строки «📅» (у повторения без даты — сегодня)
            date = slot?.date ?: today,
            pauses = rulePauses,
            onDismiss = { showRepeat = false },
            onDone = { repeat = it; showRepeat = false },
            withAfterDone = addKind != AddKind.HABIT,
        )
    }
}

/**
 * Строка редактора, которая открывает выбор (дата, повторение, срок цели).
 * Общая для редактора задачи и редактора цели, поэтому не private.
 *
 * - Ничего не выбрано ([value] = null): значок и глагол [action] цветом кнопок («Запланировать») —
 *   сразу видно, что сюда нажимают и что произойдёт. Серый текст читался бы как «недоступно».
 * - Выбрано: значение обычным цветом и ✕ справа, чтобы убрать выбор, не открывая шторку.
 *
 * @param onClear null — крестика нет (убирать нечего).
 */
@Composable
fun EditorActionRow(
    icon: ImageVector,
    value: String?,
    action: String,
    onClick: () -> Unit,
    onClear: (() -> Unit)?,
    clearDescription: String,
    modifier: Modifier = Modifier,
) {
    val paper = PlannerTheme.paper
    val accent = MaterialTheme.colorScheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp) // одна высота с крестиком и без — строки не прыгают
            .clickable(onClick = onClick),
    ) {
        Icon(icon, null, tint = if (value != null) paper.inkMuted else accent)
        Text(
            text = value ?: action,
            color = if (value != null) paper.ink else accent,
            style = if (value != null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f),
        )
        if (value != null && onClear != null) {
            IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, clearDescription) }
        }
    }
}

/** «⏸ На паузе до 20 октября   Продолжить» — повторение (или лекарство) сейчас на паузе. */
@Composable
fun PausedRow(pause: Pause, onResume: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Icon(Icons.Outlined.PauseCircle, null, tint = PlannerTheme.paper.inkMuted)
        Text(
            text = pausedText(pause),
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f),
        )
        TextButton(onClick = onResume) { Text(stringResource(R.string.resume)) }
    }
}

/** «Привычка — кнопкой над планом дня» и переключатель справа. */
@Composable
private fun HabitSwitchRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) =
    SwitchRow(
        icon = Icons.Outlined.SelfImprovement,
        title = stringResource(R.string.habit_switch),
        hint = stringResource(R.string.habit_switch_hint),
        checked = checked,
        onCheckedChange = onCheckedChange,
    )

/**
 * Строка редактора с переключателем: значок, название, подсказка под ним и переключатель справа.
 * Общая для редакторов задачи («Привычка») и лекарства («Напоминать», «Повторять, пока не отмечу»).
 *
 * `Modifier.toggleable` вешается на ВСЮ строку: нажать можно и на текст, не только на сам
 * маленький переключатель. Поэтому у Switch `onCheckedChange = null` — он только показывает
 * состояние, а нажатие ловит строка. Так и TalkBack прочитает строку одним целым:
 * «Привычка, …, переключатель, выключен», а не текст и переключатель по отдельности.
 */
@Composable
fun SwitchRow(
    icon: ImageVector,
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val paper = PlannerTheme.paper
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        Icon(icon, null, tint = paper.inkMuted)
        Column(
            Modifier
                .padding(start = 12.dp)
                .weight(1f)
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(hint, color = paper.inkMuted, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * «⚑ Помогает цели: Испанский» — с какой целью связана привычка. Нажатие открывает меню
 * целей, которые сейчас в работе; ✕ — убрать связь.
 *
 * Та же [EditorActionRow], что у даты и повторения: пока цели нет — действие «Связать с целью»
 * цветом кнопок, выбрали — название цели и ✕. Меню (DropdownMenu) появляется под строкой.
 *
 * @param goals все цели: название ищем среди всех (вдруг привычка связана с уже достигнутой),
 *   а выбрать можно только те, что в работе.
 */
@Composable
private fun HabitGoalRow(goals: List<Goal>, goalId: Long?, onChange: (Long?) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val title = goals.firstOrNull { it.id == goalId }?.title
    Box {
        EditorActionRow(
            icon = Icons.Outlined.Flag,
            value = title?.let { stringResource(R.string.habit_goal, it) },
            action = stringResource(R.string.habit_goal_add),
            onClick = { menuOpen = true },
            onClear = { onChange(null) },
            clearDescription = stringResource(R.string.cd_clear_habit_goal),
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            goals.filter { !it.isAchieved }.forEach { goal ->
                DropdownMenuItem(
                    text = { Text(goal.title) },
                    onClick = { onChange(goal.id); menuOpen = false },
                )
            }
        }
    }
}

/** «На паузе до 20 октября» или просто «На паузе», если пауза без даты. */
@Composable
fun pausedText(pause: Pause): String =
    pause.until?.let { stringResource(R.string.paused_until, DateTexts.dayMonth(it)) }
        ?: stringResource(R.string.paused)

/** Цветная точка списка в меню; у «Без списка» — пустой кружок. */
@Composable
private fun ListColorDot(list: TaskList) {
    val paper = PlannerTheme.paper
    Box(
        Modifier
            .size(10.dp)
            .then(
                if (list.isInbox) Modifier.border(1.dp, paper.inkFaint, CircleShape)
                else Modifier.background(paper.label(list.color), CircleShape),
            ),
    )
}

/** Название списка для экрана: у «Без списка» — из ресурсов, чтобы менялось вместе с языком телефона. */
@Composable
fun listName(list: TaskList): String =
    if (list.isInbox) stringResource(R.string.list_inbox) else list.name

/**
 * Начало повторения словами: «С сегодня», «С завтра», «С 2 октября». Время — в своей строке ниже.
 * Без дня недели: «С пт 2, 2 октября» звучало бы странно, а день недели тут и не важен.
 */
@Composable
fun startText(date: LocalDate, today: LocalDate): String {
    val day = when (date) {
        today -> stringResource(R.string.day_today_lower)
        today.plusDays(1) -> stringResource(R.string.day_tomorrow_lower)
        else -> DateTexts.dayMonth(date)
    }
    return stringResource(R.string.repeat_starting, day)
}

/** «Сегодня», «Завтра», «Вт, 29 сентября» — день задачи словами. */
@Composable
fun dayText(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.day_today)
    today.plusDays(1) -> stringResource(R.string.day_tomorrow)
    else -> DateTexts.weekdayDayMonth(date)
}

/**
 * Строка над одним днём повторения: «↻ Это один день повторения · [Всё повторение]».
 * Сразу видно, что правка — только этого дня, а кнопка открывает всё повторение: там поменять
 * все дни, поставить на паузу или удалить. Одна и та же в редакторе дня и в шторке «Запланировать».
 */
@Composable
fun OccurrenceHeader(onOpenRepeat: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Repeat, null, tint = PlannerTheme.paper.inkMuted)
        Text(
            stringResource(R.string.occurrence_one_day),
            color = PlannerTheme.paper.inkMuted,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        )
        TextButton(onClick = onOpenRepeat) { Text(stringResource(R.string.occurrence_whole_repeat)) }
    }
}
