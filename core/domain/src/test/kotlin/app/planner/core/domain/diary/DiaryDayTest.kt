package app.planner.core.domain.diary

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Какой день открывает дневник: ночью — ещё вчерашний. */
class DiaryDayTest {

    private val dec4 = LocalDate.of(2026, 12, 4)

    @Test
    fun `before five in the morning the diary opens yesterday`() {
        assertEquals(dec4.minusDays(1), DiaryDay.of(dec4.atTime(0, 0)))
        assertEquals(dec4.minusDays(1), DiaryDay.of(dec4.atTime(4, 59)))
    }

    @Test
    fun `from five in the morning the diary opens today`() {
        assertEquals(dec4, DiaryDay.of(dec4.atTime(5, 0)))
        assertEquals(dec4, DiaryDay.of(LocalDateTime.of(dec4, LocalTime.MAX)))
    }
}
