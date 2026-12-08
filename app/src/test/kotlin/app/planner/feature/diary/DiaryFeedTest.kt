package app.planner.feature.diary

import app.planner.core.domain.model.DiaryAnswer
import app.planner.core.domain.model.DiaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Лента дневника: поиск, отрывок вокруг найденного, месяцы и «Год назад». */
class DiaryFeedTest {

    private fun entry(date: LocalDate, vararg texts: String) =
        DiaryEntry(date = date, answers = texts.map { DiaryAnswer(null, it) })

    private val dec4 = entry(LocalDate.of(2026, 12, 4), "Чай с мамой на кухне")
    private val dec1 = entry(LocalDate.of(2026, 12, 1), "Ещё один длинный день")
    private val nov30 = entry(LocalDate.of(2026, 11, 30), "Тихий вечер")
    private val all = listOf(dec4, dec1, nov30)

    /** В тестах ищем только по тексту записи — экран добавляет ещё вопросы и слова. */
    private fun search(query: String) = DiaryFeed.search(all, query) { DiaryFeed.text(it) }

    @Test
    fun `empty query shows every entry`() {
        assertEquals(all, search(""))
        assertEquals(all, search("   "))
    }

    @Test
    fun `search ignores case and the difference between е and ё`() {
        assertEquals(listOf(dec4), search("ЧАЙ"))
        assertEquals(listOf(dec1), search("еще"))
        assertEquals(listOf(dec1), search("ЕЩЁ"))
        assertEquals(emptyList<DiaryEntry>(), search("кофе"))
    }

    @Test
    fun `card text joins answers and squeezes line breaks`() {
        val e = entry(LocalDate.of(2026, 12, 4), "Первое\n\nвторое  ", "", "  третье")
        assertEquals("Первое второе · третье", DiaryFeed.text(e))
    }

    @Test
    fun `snippet without search is the whole text`() {
        assertEquals(Snippet("Тихий вечер"), DiaryFeed.snippet("Тихий вечер", ""))
    }

    @Test
    fun `match near the start keeps the text and marks every match`() {
        val s = DiaryFeed.snippet("Мама звонила, потом мама пришла", "мама")
        assertEquals("Мама звонила, потом мама пришла", s.text)
        assertEquals(listOf(0..3, 20..23), s.matches)
    }

    @Test
    fun `far match starts the snippet at a word shortly before it`() {
        val text = "Сначала было очень много дел и разговоров на работе, а вечером пришла ёлка"
        val s = DiaryFeed.snippet(text, "елка")
        assertTrue(s.text.startsWith("…"))
        // Отрывок начинается с целого слова, а найденное в нём — недалеко от начала
        assertTrue(s.text[1] != ' ' && text.contains(s.text.drop(1)))
        val match = s.matches.single()
        assertEquals("ёлка", s.text.substring(match.first, match.last + 1))
        assertTrue(match.first <= 40)
    }

    @Test
    fun `entries are grouped by month in their order`() {
        val months = DiaryFeed.byMonth(all)
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11)), months.map { it.first })
        assertEquals(listOf(dec4, dec1), months.first().second)
    }

    @Test
    fun `year ago finds the entry of the same day last year`() {
        val lastYear = entry(LocalDate.of(2025, 12, 4), "Год назад")
        assertEquals(lastYear, DiaryFeed.yearAgo(all + lastYear, LocalDate.of(2026, 12, 4)))
        assertNull(DiaryFeed.yearAgo(all, LocalDate.of(2026, 12, 4)))
    }

    @Test
    fun `year ago from 29 February is 28 February`() {
        val feb28 = entry(LocalDate.of(2027, 2, 28), "Зима")
        assertEquals(feb28, DiaryFeed.yearAgo(listOf(feb28), LocalDate.of(2028, 2, 29)))
    }
}
