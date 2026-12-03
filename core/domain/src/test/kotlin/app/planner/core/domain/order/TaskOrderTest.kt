package app.planner.core.domain.order

import app.planner.core.domain.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Порядок, который расставляет человек: в списке и в дне. */
class TaskOrderTest {

    private val today = LocalDate.of(2026, 11, 16)

    /** Задача, созданная в [minute]-ю минуту — чтобы порядок «по времени создания» был виден. */
    private fun task(title: String, minute: Long, date: LocalDate? = null, listPosition: Int? = null) =
        Task(
            id = minute,
            title = title,
            date = date,
            listId = 1,
            listPosition = listPosition,
            createdAt = Instant.ofEpochSecond(minute * 60),
        )

    @Test
    fun `list - placed first, then not placed by creation, dated last by date`() {
        val tasks = listOf(
            task("Врач", 1, date = today.plusDays(3)),
            task("Новая", 5),
            task("Книга", 2, listPosition = 1),
            task("Плитка", 3, listPosition = 0),
            task("Банк", 4, date = today.plusDays(1), listPosition = 0), // с датой место не важно
            task("Старая", 0),
        )

        val ordered = tasks.sortedWith(TaskOrder.inList).map { it.title }

        assertEquals(listOf("Плитка", "Книга", "Старая", "Новая", "Банк", "Врач"), ordered)
    }

    @Test
    fun `day rank - placed by position, not placed after them`() {
        assertEquals(2, TaskOrder.dayRank(Task(title = "A", dayPosition = 2)))
        assertEquals(Int.MAX_VALUE, TaskOrder.dayRank(Task(title = "B")))
    }

    @Test
    fun `moved to another day or list - place is reset`() {
        val old = Task(id = 1, title = "A", date = today, listId = 1, dayPosition = 3, listPosition = 2)

        val moved = TaskOrder.keepOrReset(old, old.copy(date = today.plusDays(1)))
        assertNull(moved.dayPosition)
        assertEquals(2, moved.listPosition) // список тот же — место в нём осталось

        val otherList = TaskOrder.keepOrReset(old, old.copy(listId = 7))
        assertNull(otherList.listPosition)
        assertEquals(3, otherList.dayPosition)

        // Поменяли только название — всё на месте; новая задача (old = null) — как есть
        assertEquals(old.copy(title = "B"), TaskOrder.keepOrReset(old, old.copy(title = "B")))
        assertEquals(old, TaskOrder.keepOrReset(null, old))
    }
}
