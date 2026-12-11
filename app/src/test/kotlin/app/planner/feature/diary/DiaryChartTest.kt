package app.planner.feature.diary

import app.planner.core.domain.model.DiaryEntry
import app.planner.core.domain.model.Energy
import app.planner.core.domain.model.Mood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** График настроения и сил: дни месяца, разрывы линии, сводка для TalkBack, с какого месяца листать. */
class DiaryChartTest {

    private val nov = YearMonth.of(2026, 11)
    private fun day(d: Int) = nov.atDay(d)

    @Test
    fun `month has every day, unmarked days are empty`() {
        val entries = listOf(
            DiaryEntry(day(3), mood = Mood.GOOD),
            DiaryEntry(day(4), energy = Energy.LOW),
            DiaryEntry(LocalDate.of(2026, 12, 1), mood = Mood.GREAT), // другой месяц — не попадает
        )
        val days = DiaryChart.month(entries, nov)
        assertEquals(30, days.size)
        assertEquals(ChartDay(day(3), Mood.GOOD), days[2])
        assertEquals(ChartDay(day(4), energy = Energy.LOW), days[3])
        assertEquals(2, days.count { it.marked })
        // Февраль високосного года — 29 дней
        assertEquals(29, DiaryChart.month(emptyList(), YearMonth.of(2028, 2)).size)
    }

    @Test
    fun `line breaks on a day without mood`() {
        val days = DiaryChart.month(
            listOf(
                DiaryEntry(day(1), mood = Mood.GOOD),
                DiaryEntry(day(2), mood = Mood.EVEN),
                // 3-го только силы — настроения нет, линия рвётся
                DiaryEntry(day(3), energy = Energy.HIGH),
                DiaryEntry(day(4), mood = Mood.LOW),
                DiaryEntry(day(30), mood = Mood.GREAT),
            ),
            nov,
        )
        val runs = DiaryChart.runs(days).map { run -> run.map { it.date.dayOfMonth } }
        assertEquals(listOf(listOf(1, 2), listOf(4), listOf(30)), runs)
    }

    @Test
    fun `mood counts go from great to hard and skip moods that were not there`() {
        val days = listOf(
            ChartDay(day(1), Mood.EVEN),
            ChartDay(day(2), Mood.GREAT),
            ChartDay(day(3), Mood.EVEN),
            ChartDay(day(4)),
        )
        assertEquals(listOf(Mood.GREAT to 1, Mood.EVEN to 2), DiaryChart.moodCounts(days))
    }

    @Test
    fun `first month is the earliest month with marks`() {
        val entries = listOf(
            DiaryEntry(day(20), mood = Mood.GOOD),
            DiaryEntry(LocalDate.of(2026, 9, 5), energy = Energy.NORMAL),
            // Только текст, без отметок — на графике его не видно, листать к нему незачем
            DiaryEntry(LocalDate.of(2026, 6, 1)),
        )
        assertEquals(YearMonth.of(2026, 9), DiaryChart.firstMonth(entries))
        assertNull(DiaryChart.firstMonth(listOf(DiaryEntry(day(1)))))
    }
}
