package app.planner.core.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.planner.core.data.db.PlannerDatabase
import app.planner.core.domain.model.Slot
import app.planner.core.domain.model.Task
import app.planner.core.domain.model.TaskList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Свой порядок задач на настоящей базе (в памяти): что расставили — записалось,
 * а при переезде на другой день или в другой список место сбрасывается (TaskOrder.keepOrReset).
 */
@RunWith(AndroidJUnit4::class)
class RoomTaskRepositoryOrderTest {

    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        PlannerDatabase::class.java,
    ).build()
    private val lists = RoomTaskListRepository(db)
    private val tasks = RoomTaskRepository(db, lists)
    private val today = LocalDate.of(2026, 11, 16)

    @After
    fun close() = db.close()

    @Test
    fun dayOrderIsSavedAndResetWhenTaskMovesToAnotherDay() = runBlocking {
        val bread = tasks.addOrUpdate(Task(title = "Хлеб", date = today))
        val call = tasks.addOrUpdate(Task(title = "Позвонить", date = today))

        tasks.setDayOrder(listOf(call, bread))
        assertEquals(0, tasks.getTask(call)!!.dayPosition)
        assertEquals(1, tasks.getTask(bread)!!.dayPosition)

        // Переименовали — место на месте; перенесли на завтра — места в дне больше нет
        tasks.addOrUpdate(tasks.getTask(bread)!!.copy(title = "Купить хлеб"))
        assertEquals(1, tasks.getTask(bread)!!.dayPosition)
        tasks.schedule(bread, Slot(today.plusDays(1)))
        assertEquals(null, tasks.getTask(bread)!!.dayPosition)
    }

    @Test
    fun listOrderIsSavedAndResetWhenTaskMovesToAnotherList() = runBlocking {
        val home = lists.upsert(TaskList(name = "Дом"))
        val books = lists.upsert(TaskList(name = "Книги"))
        val tiles = tasks.addOrUpdate(Task(title = "Плитка", listId = home))
        val lamp = tasks.addOrUpdate(Task(title = "Лампа", listId = home))

        tasks.setListOrder(listOf(lamp, tiles))
        assertEquals(0, tasks.getTask(lamp)!!.listPosition)

        tasks.addOrUpdate(tasks.getTask(lamp)!!.copy(listId = books))
        assertEquals(null, tasks.getTask(lamp)!!.listPosition)
        assertEquals(1, tasks.getTask(tiles)!!.listPosition)
    }
}
