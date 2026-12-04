package app.planner.core.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.planner.core.data.db.PlannerDatabase
import app.planner.core.domain.diary.AnsweredQuestion
import app.planner.core.domain.model.DiaryAnswer
import app.planner.core.domain.model.DiaryEntry
import app.planner.core.domain.model.Emotion
import app.planner.core.domain.model.Mood
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

/**
 * Дневник на настоящей базе (в памяти): запись дня заменяется целиком, пустая не хранится,
 * а история ответов для выбора вопроса берёт только ответы на вопросы.
 */
@RunWith(AndroidJUnit4::class)
class RoomDiaryRepositoryTest {

    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        PlannerDatabase::class.java,
    ).build()
    private val diary = RoomDiaryRepository(db)
    private val dec3 = LocalDate.of(2026, 12, 3)

    // Время — целыми миллисекундами, как его хранит база
    private val at = Instant.ofEpochMilli(1_000)

    @After
    fun close() = db.close()

    @Test
    fun entryIsReplacedWholeAndKeepsOrderOfAnswers() = runBlocking {
        diary.save(DiaryEntry(dec3, mood = Mood.LOW, answers = listOf(DiaryAnswer("good_small", "Чай")), updatedAt = at))

        // Дописали: второй ответ, свободный текст, эмоции; настроение поменяли
        val more = DiaryEntry(
            date = dec3,
            mood = Mood.GOOD,
            emotions = setOf(Emotion.TIRED, Emotion.CALM),
            answers = listOf(DiaryAnswer("good_small", "Чай с мамой"), DiaryAnswer(null, "Длинный день")),
            updatedAt = at,
        )
        diary.save(more)

        assertEquals(more, diary.observeEntry(dec3).first())
        assertEquals(1, diary.observeEntries().first().size)
    }

    @Test
    fun emptyEntryIsNotKept() = runBlocking {
        diary.save(DiaryEntry(dec3, mood = Mood.EVEN, updatedAt = at))
        // Сняли настроение, а ответ оставили пустым — записи дня больше нет
        diary.save(DiaryEntry(dec3, answers = listOf(DiaryAnswer("good_small", "  ")), updatedAt = at))

        assertNull(diary.observeEntry(dec3).first())
        assertTrue(db.diaryDao().getAllAnswers().isEmpty())
    }

    @Test
    fun answeredSinceTakesOnlyAnsweredQuestions() = runBlocking {
        diary.save(
            DiaryEntry(
                date = dec3,
                answers = listOf(DiaryAnswer("hard_day", "Ссора"), DiaryAnswer(null, "Мысли"), DiaryAnswer("good_small", " ")),
                updatedAt = at,
            ),
        )
        diary.save(DiaryEntry(dec3.minusDays(30), answers = listOf(DiaryAnswer("good_small", "Давно")), updatedAt = at))

        assertEquals(listOf(AnsweredQuestion(dec3, "hard_day")), diary.answeredSince(dec3.minusDays(14)))
    }
}
