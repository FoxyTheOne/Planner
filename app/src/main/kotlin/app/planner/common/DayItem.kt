package app.planner.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.planner.R
import app.planner.core.designsystem.component.TaskRow
import app.planner.core.designsystem.theme.PlannerTheme
import app.planner.core.domain.model.PartOfDay
import app.planner.core.domain.model.Task
import app.planner.core.domain.model.TaskList
import app.planner.core.domain.model.TaskStatus
import app.planner.core.domain.order.TaskOrder
import app.planner.core.domain.recurrence.Occurrence
import app.planner.core.domain.recurrence.Recurrence
import app.planner.core.domain.reminder.Reminders
import java.time.LocalDate
import java.time.LocalTime

/**
 * Начало заметки задачи — для серой подписи под названием в плане, списке и цели («каб. 214»).
 * Берём первую непустую строку: заметка может быть длинной, а в строке задачи нужно только
 * то, что важно увидеть на ходу. Целиком заметка — в редакторе. Заметки нет — null, подписи нет.
 *
 * `lineSequence()` — строки текста по одной, «лениво»: дальше первой непустой не читаем.
 */
val Task.notePreview: String?
    get() = note.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }

/**
 * Строка дня: обычная задача или день повторения (полив, бассейн).
 * Одна и та же для «Сегодня», «Недели» и почасового «Дня».
 *
 * Это снова `sealed interface`, как Repeat: вариантов ровно два, и у каждого свои данные.
 * Экран делает `when (item)`: задачу можно отметить, открыть, смахнуть; день повторения — отметить.
 */
sealed interface DayItem {
    /** Ключ для LazyColumn. У задачи и правила id могут совпасть (оба 1), поэтому с приставкой. */
    val key: String

    /** Время, по которому строка встаёт в дне; null — без времени, после тех, у кого оно есть. */
    val time: LocalTime?

    /** Сделанное опускается вниз раздела. */
    val isDone: Boolean

    /**
     * Место среди дел без времени, если их расставляли перетаскиванием (см. TaskOrder.dayRank).
     * У дня повторения, который ещё не стал задачей, места нет — он после расставленных дел.
     */
    val dayRank: Int

    /** Часть дня без точного времени («утро», «день», «вечер»); null — в любое время. */
    val partOfDay: PartOfDay?

    data class TaskItem(val task: Task) : DayItem {
        override val key get() = "task_${task.id}"
        override val time get() = task.time
        override val isDone get() = task.isDone
        override val partOfDay get() = task.partOfDay
        override val dayRank get() = TaskOrder.dayRank(task)
    }

    /** День повторения, ещё не отмеченный: строится по правилу, в базе его нет. */
    data class RepeatItem(val occurrence: Occurrence) : DayItem {
        override val key get() = "rule_${occurrence.rule.id}"
        override val time get() = occurrence.rule.time
        override val partOfDay get() = occurrence.rule.partOfDay
        override val dayRank get() = Int.MAX_VALUE

        // Строка по правилу всегда «не сделано»: отмеченный день становится задачей (TaskItem)
        override val isDone get() = false
    }
}

/**
 * Строка как задача — для действий, которые умеют работать только с задачами (перенос, «Запланировать»).
 * У дня повторения это черновик: задача с id = 0, ruleId и occurrenceDate (см. Recurrence.toTask).
 * Сохранят его — и день повторения станет настоящей задачей на новой дате.
 */
fun DayItem.asTask(): Task = when (this) {
    is DayItem.TaskItem -> task
    is DayItem.RepeatItem -> Recurrence.toTask(occurrence, TaskStatus.OPEN)
}

/**
 * Задачи и дни повторений одного дня — в одну кучу, по времени (без времени — в конце);
 * дела без времени — как их расставили (dayRank), нерасставленные и дни повторений — после них.
 * Сортировка «устойчивая»: у кого время и место одинаковые, остаются в том порядке, в каком пришли из базы.
 */
fun dayItems(tasks: List<Task>, occurrences: List<Occurrence>): List<DayItem> =
    (tasks.map { DayItem.TaskItem(it) } + occurrences.map { DayItem.RepeatItem(it) })
        .sortedWith(compareBy<DayItem, LocalTime?>(nullsLast()) { it.time }.thenBy { it.dayRank })

/**
 * Строка дня для «Сегодня», «Недели» и «Дня»: задача или день повторения — оба через [TaskRow].
 * У дня повторения справа значок ↻, у цикла под названием — дела этого дня.
 * У шага цели под названием — «шаг к цели «…»»: видно, ради чего это дело.
 * («Сегодня» оборачивает строку в свайп «на завтра / запланировать», а рисует её этой же функцией.)
 *
 * @param goalTitles названия целей по id — для подписи под шагом цели.
 * @param onEdit тап по строке — открыть в редакторе. У дня повторения это редактор именно этого дня:
 *   сверху «Это один день повторения · Всё повторение», а поменяли время или название — спросим, к чему это относится.
 */
@Composable
fun DayItemRow(
    item: DayItem,
    lists: List<TaskList>,
    goalTitles: Map<Long, String>,
    onToggle: (Task) -> Unit,
    onCompleteOccurrence: (Occurrence) -> Unit,
    onEdit: (Task) -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.cd_mark_done)
    when (item) {
        is DayItem.TaskItem -> {
            val task = item.task
            TaskRow(
                title = task.title,
                done = task.isDone,
                onToggle = { onToggle(task) },
                onClick = { onEdit(task) },
                modifier = modifier,
                time = task.time?.let(DateTexts::time),
                // У дня повторения — значок ↻ и дела этого дня (они лежат в заметке),
                // а у перенесённого ещё и «вместо ср 7»: видно, откуда он взялся
                // У дня повторения — дела цикла и «вместо ср 7» (см. occurrenceSubtitle).
                // У обычной задачи — начало заметки, а у шага цели ещё и его цель, через точку:
                // У подготовки к дню «раз в год» — к какому дню и сколько осталось: «21 октября · через 30 дней».
                // LocalDate.now() — подпись пересчитается при следующей перерисовке; в полночь экран и так обновится
                // «взять паспорт · шаг к цели «Ремонт»». Цель не нашлась (её как раз удаляют) — без неё
                subtitle = if (task.isOccurrence) occurrenceSubtitle(task) else listOfNotNull(
                    task.notePreview,
                    task.prepFor?.let { prepSubtitle(it, LocalDate.now()) },
                    task.goalId?.let(goalTitles::get)
                        ?.let { stringResource(R.string.goal_step_subtitle, it) },
                ).joinToString(" · ").ifEmpty { null },
                // ↻ — и у дня повторения, и у «следующего раза» повторения «после выполнения»
                repeating = task.repeatRuleId != null,
                reminder = Reminders.hasReminder(task),
                labelColor = labelColorOf(task.listId, lists),
                toggleDescription = description,
            )
        }

        is DayItem.RepeatItem -> {
            val rule = item.occurrence.rule
            TaskRow(
                title = rule.title,
                done = false,
                onToggle = { onCompleteOccurrence(item.occurrence) },
                // Редактор этого дня, а не всего повторения: правка одного дня не должна молча менять все
                onClick = { onEdit(item.asTask()) },
                modifier = modifier,
                time = rule.time?.let(DateTexts::time),
                subtitle = item.occurrence.details,
                repeating = true,
                reminder = Reminders.hasReminder(rule),
                labelColor = labelColorOf(rule.listId, lists),
                toggleDescription = description,
            )
        }
    }
}

/**
 * Вторая строка дня повторения: дела цикла и, если день перенесли, — с какого дня.
 * «фикус · вместо ср 7». Если в среду и четверг по правилу бассейн, а средний перенесли на четверг,
 * в четверг будет две строки — и подпись объясняет, почему.
 */
@Composable
private fun occurrenceSubtitle(task: Task): String? {
    val from = task.occurrenceDate
    val moved = if (from != null && from != task.date) {
        stringResource(R.string.occurrence_moved_from, DateTexts.shortDay(from).lowercase())
    } else null
    return listOfNotNull(task.note.ifEmpty { null }, moved).joinToString(" · ").ifEmpty { null }
}

/** Цвет точки-метки по id списка (у задач и у правил повторения). У «Без списка» точки нет. */
@Composable
fun labelColorOf(listId: Long?, lists: List<TaskList>) =
    lists.firstOrNull { it.id == listId && !it.isInbox }?.let { PlannerTheme.paper.label(it.color) }

/**
 * Можно ли перетащить строку в её части дня («Сегодня», экран дня): только несделанную задачу без времени.
 * У дела со временем место задаёт время, день повторения ещё не задача (ему некуда записать место),
 * сделанное — внизу.
 */
val DayItem.isMovable: Boolean get() = this is DayItem.TaskItem && !isDone && time == null
