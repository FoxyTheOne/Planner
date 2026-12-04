package app.planner.feature.diary

import app.planner.core.domain.model.QuestionTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Банк вопросов дневника. Его пишут руками, строка за строкой, — легко скопировать строку
 * и забыть поменять ключ или текст. Тогда два вопроса делили бы один ключ, и над ответом
 * мог бы показаться чужой вопрос.
 */
class DiaryBankTest {

    @Test
    fun `keys and texts are unique`() {
        val keys = DiaryBank.questions.map { it.key }
        assertEquals("ключи вопросов повторяются", keys.size, keys.toSet().size)

        val texts = keys.map { DiaryBank.textOf(it) }
        assertTrue("у каждого вопроса есть текст", texts.all { it != null })
        assertEquals("два вопроса с одним текстом", texts.size, texts.toSet().size)
    }

    @Test
    fun `every theme has questions to choose from`() {
        val byTheme = DiaryBank.questions.groupBy { it.theme }
        // Хотя бы пять в каждой теме — иначе один и тот же вопрос выпадал бы слишком часто
        QuestionTheme.entries.forEach { theme ->
            assertTrue("мало вопросов в теме $theme", byTheme[theme].orEmpty().size >= 5)
        }
    }

    @Test
    fun `unknown key has no text`() {
        assertNull(DiaryBank.textOf("from_the_future"))
    }
}
