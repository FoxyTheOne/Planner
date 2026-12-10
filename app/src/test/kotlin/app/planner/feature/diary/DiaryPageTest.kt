package app.planner.feature.diary

import app.planner.core.domain.diary.DiaryQuestions
import app.planner.core.domain.model.DiaryAnswer
import app.planner.core.domain.model.DiaryEntry
import app.planner.core.domain.model.DiaryQuestion
import app.planner.core.domain.model.Mood
import app.planner.core.domain.model.QuestionTheme.GOOD
import app.planner.core.domain.model.QuestionTheme.STATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Страница дня: какие вопросы на ней стоят, «↻», «+ Ещё вопрос» и сборка записи из страницы. */
class DiaryPageTest {

    private val dec4 = LocalDate.of(2026, 12, 4)
    private val bank = listOf(
        DiaryQuestion("good_1", GOOD),
        DiaryQuestion("good_2", GOOD),
        DiaryQuestion("state_1", STATE),
    )
    private val at = Instant.ofEpochMilli(1_000)

    @Test
    fun `new day shows the question of the day`() {
        val page = DiaryPage.open(null, dec4, bank, emptyList())
        val ofTheDay = DiaryQuestions.pick(bank, dec4, emptyList(), ofTheDay = true)!!
        assertEquals(listOf(PageQuestion(ofTheDay.key)), page.questions)
        assertEquals("", page.notes)
    }

    @Test
    fun `written day shows its answers and notes, without a new question`() {
        val entry = DiaryEntry(
            date = dec4,
            mood = Mood.GOOD,
            answers = listOf(DiaryAnswer("state_1", "Спокойно"), DiaryAnswer(null, "Гуляли")),
            updatedAt = at,
        )
        val page = DiaryPage.open(entry, dec4, bank, emptyList())

        assertEquals(listOf(PageQuestion("state_1", "Спокойно")), page.questions)
        assertEquals("Гуляли", page.notes)
        assertEquals(Mood.GOOD, page.mood)
        // Туда и обратно — та же запись
        assertEquals(entry, page.toEntry(at))
    }

    @Test
    fun `day with only notes still gets a question`() {
        val entry = DiaryEntry(dec4, answers = listOf(DiaryAnswer(null, "Гуляли")), updatedAt = at)
        val page = DiaryPage.open(entry, dec4, bank, emptyList())
        assertEquals(1, page.questions.size)
        assertEquals("Гуляли", page.notes)
    }

    @Test
    fun `refresh changes an empty question and goes round when all are seen`() {
        var page = DiaryPage.open(null, dec4, bank, emptyList())
        var skipped = emptySet<String>()
        val seen = mutableListOf(page.questions.single().key)
        // Ещё два нажатия — увидели весь банк, без повторов
        repeat(2) {
            val (next, nowSkipped) = DiaryPage.refresh(page, 0, bank, emptyList(), skipped)!!
            page = next
            skipped = nowSkipped
            seen += page.questions.single().key
        }
        assertEquals(bank.map { it.key }.toSet(), seen.toSet())
        // Дальше — по кругу, «↻» не кончается
        val (again, _) = DiaryPage.refresh(page, 0, bank, emptyList(), skipped)!!
        assertNotEquals(page.questions.single().key, again.questions.single().key)
    }

    @Test
    fun `refresh does not replace a written answer`() {
        val page = DiaryPage.open(null, dec4, bank, emptyList())
        val written = page.copy(questions = listOf(page.questions.single().copy(answer = "Чай")))
        assertNull(DiaryPage.refresh(written, 0, bank, emptyList(), emptySet()))
    }

    @Test
    fun `one more question adds a new one until the bank runs out`() {
        var page = DiaryPage.open(null, dec4, bank, emptyList())
        repeat(2) { page = DiaryPage.addQuestion(page, bank, emptyList(), emptySet())!!.first }

        assertEquals(bank.map { it.key }.toSet(), page.keysOnPage)
        assertFalse(DiaryPage.hasMore(page, bank, emptyList()))
        assertNull(DiaryPage.addQuestion(page, bank, emptyList(), emptySet()))
    }

    @Test
    fun `page matches its saved entry, whatever empty questions are shown`() {
        val empty = DiaryPage.open(null, dec4, bank, emptyList())
        assertTrue(DiaryPage.matches(null, empty))
        // Пролистали вопрос «↻» — в базе по-прежнему пусто, страница та же по содержанию
        val refreshed = DiaryPage.refresh(empty, 0, bank, emptyList(), emptySet())!!.first
        assertTrue(DiaryPage.matches(null, refreshed))

        val page = refreshed.copy(mood = Mood.EVEN)
        val saved = page.toEntry(at).let { e -> e.copy(answers = e.answers.filter { it.text.isNotBlank() }) }
        assertTrue(DiaryPage.matches(saved, page))
        // Запись поменяли где-то ещё (например, восстановили копию) — уже не совпадает
        assertFalse(DiaryPage.matches(saved.copy(mood = Mood.GREAT), page))
        assertFalse(DiaryPage.matches(null, page))
    }

    @Test
    fun `unanswered questions and empty notes are not part of the entry`() {
        val page = DiaryPage.open(null, dec4, bank, emptyList()).copy(notes = " ")
        // Пустой ответ в записи есть, но хранилище его отбросит; заметок «из пробела» нет вовсе
        assertTrue(page.toEntry(at).answers.none { it.questionKey == null })
        assertTrue(page.toEntry(at).isEmpty)
    }
}
