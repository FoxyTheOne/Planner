package app.planner.core.domain.diary

import app.planner.core.domain.model.DiaryAnswer
import app.planner.core.domain.model.DiaryEntry
import app.planner.core.domain.model.DiaryQuestion
import app.planner.core.domain.model.QuestionTheme.GOOD
import app.planner.core.domain.model.QuestionTheme.HARD
import app.planner.core.domain.model.QuestionTheme.STATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Выбор вопроса дня в дневнике: повторы, трудные вопросы, «↻». */
class DiaryQuestionsTest {

    private val monday = LocalDate.of(2026, 11, 30)

    private val bank = listOf(
        DiaryQuestion("good_1", GOOD),
        DiaryQuestion("good_2", GOOD),
        DiaryQuestion("state_1", STATE),
        DiaryQuestion("hard_1", HARD),
        DiaryQuestion("hard_2", HARD),
    )

    @Test
    fun `question of the day is the same every time the diary is opened`() {
        val first = DiaryQuestions.pick(bank, monday, emptyList())
        repeat(5) { assertEquals(first, DiaryQuestions.pick(bank, monday, emptyList())) }
        // И не зависит от того, в каком порядке пришёл банк
        assertEquals(first, DiaryQuestions.pick(bank.reversed(), monday, emptyList()))
    }

    @Test
    fun `refresh goes through all questions and then runs out`() {
        val seen = mutableSetOf<String>()
        while (true) {
            val next = DiaryQuestions.pick(bank, monday, emptyList(), skip = seen) ?: break
            assertTrue("вопрос не должен повториться", seen.add(next.key))
        }
        assertEquals(bank.map { it.key }.toSet(), seen)
    }

    @Test
    fun `question of the day is never hard`() {
        // Сто дней подряд: вопрос дня — ни разу не трудный. Листая «↻», до трудных дойти можно —
        // это проверяет `refresh goes through all questions and then runs out`
        for (days in 0L until 100L) {
            val ofTheDay = DiaryQuestions.pick(bank, monday.plusDays(days), emptyList(), ofTheDay = true)
            assertNotEquals(HARD, ofTheDay?.theme)
        }
        // Только трудные в банке — вопроса дня нет вовсе (лучше пустая страница, чем сразу о тяжёлом)
        assertNull(DiaryQuestions.pick(bank.filter { it.theme == HARD }, monday, emptyList(), ofTheDay = true))
    }

    @Test
    fun `hard question - not more often than once in four days`() {
        val hardOnMonday = listOf(AnsweredQuestion(monday, "hard_1"))
        val onlyHard = bank.filter { it.theme == HARD }

        // Вторник, среда, четверг — трудных не предлагаем, даже если других вопросов нет
        for (days in 1L..3L) {
            assertNull(DiaryQuestions.pick(onlyHard, monday.plusDays(days), hardOnMonday))
        }
        // Пятница — снова можно; и тот, на который уже отвечали, предлагаем последним
        assertEquals("hard_2", DiaryQuestions.pick(onlyHard, monday.plusDays(4), hardOnMonday)?.key)
        // Трудный уже был сегодня — второго сегодня не будет («+ Ещё вопрос»)
        val next = DiaryQuestions.pick(bank, monday, hardOnMonday, skip = setOf("hard_1"))
        assertNotEquals(HARD, next?.theme)
    }

    @Test
    fun `answered lately is not repeated while there is a choice`() {
        val answered = bank.filter { it.key != "state_1" }.map { AnsweredQuestion(monday.minusDays(3), it.key) }
        assertEquals("state_1", DiaryQuestions.pick(bank, monday, answered)?.key)

        // Всё уже было — повторяем, а не молчим
        val all = bank.map { AnsweredQuestion(monday.minusDays(5), it.key) }
        assertTrue(DiaryQuestions.pick(bank, monday, all) != null)

        // Две недели прошло — вопрос снова «свежий»
        val longAgo = listOf(AnsweredQuestion(monday.minusDays(DiaryQuestions.REPEAT_GAP_DAYS.toLong()), "state_1"))
        val onlyState = bank.filter { it.key == "state_1" }
        assertEquals("state_1", DiaryQuestions.pick(onlyState, monday, longAgo)?.key)
    }

    @Test
    fun `history takes only answered questions, not free text or empty answers`() {
        val entry = DiaryEntry(
            date = monday,
            answers = listOf(
                DiaryAnswer("good_1", "Солнце утром"),
                DiaryAnswer(null, "Просто мысли"),
                DiaryAnswer("hard_1", "  "),
            ),
        )
        assertEquals(listOf(AnsweredQuestion(monday, "good_1")), DiaryQuestions.answeredIn(listOf(entry)))
    }

    @Test
    fun `entry without words and marks is empty`() {
        assertTrue(DiaryEntry(monday, answers = listOf(DiaryAnswer(null, " "))).isEmpty)
        assertTrue(!DiaryEntry(monday, answers = listOf(DiaryAnswer(null, "День"))).isEmpty)
    }
}
