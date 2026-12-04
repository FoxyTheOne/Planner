package app.planner.core.domain.diary

import app.planner.core.domain.recurrence.HabitDay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Какой день открывает дневник.
 *
 * Ночью пишут обычно про прошедший день: в 01:20 «сегодня» по календарю только началось,
 * а рассказать хочется о вечере. Поэтому до [HabitDay.YESTERDAY_UNTIL] (5 утра) дневник
 * открывает вчерашнюю запись — так же, как «Сегодня» до пяти утра показывает вчерашние привычки.
 * Перейти на сегодняшнюю запись можно кнопкой на странице дня.
 */
object DiaryDay {

    /** Ночь ли сейчас — время, когда дневник открывает вчерашний день. */
    fun isNight(now: LocalTime): Boolean = HabitDay.showsYesterday(now)

    /** День записи, которую дневник откроет в момент [now]. */
    fun of(now: LocalDateTime): LocalDate =
        if (isNight(now.toLocalTime())) now.toLocalDate().minusDays(1) else now.toLocalDate()
}
