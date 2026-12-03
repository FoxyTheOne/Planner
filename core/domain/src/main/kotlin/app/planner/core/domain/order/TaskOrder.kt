package app.planner.core.domain.order

import app.planner.core.domain.model.Task

/**
 * Порядок задач, который расставляет сам человек: в списке и в дне (перетаскиванием).
 *
 * Хранится в двух полях задачи — [Task.listPosition] и [Task.dayPosition]. Пустое (null) значит
 * «не расставляли»: такие задачи идут после расставленных, в прежнем порядке — по времени создания.
 * Поэтому новая задача встаёт в конец, а пока ничего не перетаскивали, всё выглядит как раньше.
 *
 * Чистые правила без базы — проверяются тестами (TaskOrderTest).
 */
object TaskOrder {

    /**
     * Задачи списка по порядку:
     * 1. Без даты («когда-нибудь») — как расставили; нерасставленные — после них, по времени создания.
     * 2. С датой — по дате и времени: их порядок задаёт календарь, а не перетаскивание.
     */
    val inList: Comparator<Task> = compareBy<Task> { it.date != null }
        .thenBy { if (it.date == null) it.listPosition ?: Int.MAX_VALUE else 0 }
        .thenBy(nullsFirst()) { it.date }
        .thenBy(nullsFirst()) { it.time }
        .thenBy { it.createdAt }

    /** Место дела в его дне для сортировки: расставленные — по месту, нерасставленные — после них. */
    fun dayRank(task: Task): Int = task.dayPosition ?: Int.MAX_VALUE

    /**
     * Задачу сохраняют: [old] — какой она была в базе (null — новая), [new] — какой станет.
     * Переехала на другой день — место в дне сбрасывается: в новом дне свой порядок, и старое
     * место там ничего не значит. В другой список — так же место в списке.
     */
    fun keepOrReset(old: Task?, new: Task): Task {
        if (old == null) return new
        return new.copy(
            dayPosition = new.dayPosition.takeIf { old.date == new.date },
            listPosition = new.listPosition.takeIf { old.listId == new.listId },
        )
    }
}
