package app.planner.feature.diary

import app.planner.core.domain.model.DiaryEntry
import app.planner.core.domain.model.Energy
import app.planner.core.domain.model.Mood
import java.time.LocalDate
import java.time.YearMonth

/**
 * Один день на графике: что отмечено. null — не отмечали (на графике — пустое место, а не «плохой день»).
 */
data class ChartDay(val date: LocalDate, val mood: Mood? = null, val energy: Energy? = null) {
    /** В этот день есть хоть одна отметка — по нему можно нажать и открыть запись. */
    val marked: Boolean get() = mood != null || energy != null
}

/**
 * Правила графика настроения и сил — без рисования, поэтому их легко проверить тестами (DiaryChartTest).
 * Рисует график DiaryChartView.
 */
object DiaryChart {

    /** Все дни месяца [month] по порядку, с отметками из [entries] (дни без записи — пустые). */
    fun month(entries: List<DiaryEntry>, month: YearMonth): List<ChartDay> {
        val byDate = entries.associateBy { it.date }
        return (1..month.lengthOfMonth()).map { day ->
            val date = month.atDay(day)
            val entry = byDate[date]
            ChartDay(date, entry?.mood, entry?.energy)
        }
    }

    /**
     * Отрезки линии настроения: дни подряд, в каждом из которых настроение отмечено.
     * День без отметки разрывает линию: иначе она «проходила» бы через пропуск, будто знает,
     * каким был тот день. Отрезок из одного дня — просто точка, без линии.
     */
    fun runs(days: List<ChartDay>): List<List<ChartDay>> {
        val runs = mutableListOf<List<ChartDay>>()
        var current = mutableListOf<ChartDay>()
        for (day in days) {
            if (day.mood != null) {
                current += day
            } else if (current.isNotEmpty()) {
                runs += current
                current = mutableListOf()
            }
        }
        if (current.isNotEmpty()) runs += current
        return runs
    }

    /**
     * Сколько дней было с каждым настроением — для TalkBack («хорошо — 8 дней, ровно — 5 дней»).
     * Сверху вниз, как на графике: от «отлично» к «тяжело». Настроения, которых не было, не называем.
     */
    fun moodCounts(days: List<ChartDay>): List<Pair<Mood, Int>> =
        Mood.entries.reversed()
            .map { mood -> mood to days.count { it.mood == mood } }
            .filter { it.second > 0 }

    /** Самый ранний месяц с отметками — дальше него листать назад незачем; null — отметок нет совсем. */
    fun firstMonth(entries: List<DiaryEntry>): YearMonth? =
        entries.filter { it.mood != null || it.energy != null }.minOfOrNull { YearMonth.from(it.date) }
}
