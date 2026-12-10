package app.planner.core.domain.diary

import app.planner.core.domain.model.DiaryEntry
import app.planner.core.domain.model.DiaryQuestion
import app.planner.core.domain.model.QuestionTheme
import java.time.LocalDate
import kotlin.random.Random

/**
 * На какой вопрос в какой день отвечали — история, по которой выбирается следующий вопрос.
 * Учитываются только ОТВЕЧЕННЫЕ вопросы: пролистанный кнопкой «↻» вопрос не считается заданным.
 */
data class AnsweredQuestion(val date: LocalDate, val key: String)

/**
 * Выбор вопроса-подсказки для дневника. Чистые правила без базы — проверяются тестами (DiaryQuestionsTest).
 *
 * Правила:
 * 1. Трудные вопросы (тема HARD) — не чаще раза в [HARD_GAP_DAYS] дня: дневник не должен каждый вечер
 *    спрашивать о тяжёлом. И вопросом дня трудный не бывает вовсе — только если сама попросила
 *    другой вопрос («↻» или «+ Ещё вопрос», решили 2026-12-10): открыла дневник — а там сразу о тяжёлом,
 *    так не надо.
 * 2. На что отвечали последние [REPEAT_GAP_DAYS] дней, не повторяем — пока есть из чего выбрать.
 *    Всё уже было — повторяем: лучше знакомый вопрос, чем никакого.
 * 3. Вопрос дня один и тот же, сколько ни открывай дневник: «случайный» порядок вопросов
 *    зависит только от даты (Random с датой вместо «зерна»). Кнопка «↻» берёт следующий по этому порядку.
 */
object DiaryQuestions {

    /** Трудный вопрос — не чаще, чем раз в столько дней (задали в понедельник — следующий не раньше пятницы). */
    const val HARD_GAP_DAYS = 4

    /** Сколько дней не повторять вопрос, на который уже отвечали. */
    const val REPEAT_GAP_DAYS = 14

    /**
     * Вопрос для [date].
     *
     * @param bank все вопросы, из которых выбираем (встроенные, а потом и свои).
     * @param answered история ответов (хватит последних [REPEAT_GAP_DAYS] дней; ответы этого дня — тоже).
     * @param skip какие вопросы не предлагать: уже есть на странице дня или пролистаны кнопкой «↻».
     * @param ofTheDay выбираем вопрос дня — тот, что стоит на странице при открытии: трудных не предлагаем.
     * @return null — предлагать нечего (всё пролистали).
     */
    fun pick(
        bank: List<DiaryQuestion>,
        date: LocalDate,
        answered: List<AnsweredQuestion>,
        skip: Set<String> = emptySet(),
        ofTheDay: Boolean = false,
    ): DiaryQuestion? {
        val recent = answered.filter { it.date <= date && it.date > date.minusDays(REPEAT_GAP_DAYS.toLong()) }
        val themeOf = bank.associate { it.key to it.theme }
        // Был ли трудный вопрос за последние HARD_GAP_DAYS дней (включая сегодня)
        val hardLately = recent.any {
            themeOf[it.key] == QuestionTheme.HARD && it.date > date.minusDays(HARD_GAP_DAYS.toLong())
        }
        val recentKeys = recent.map { it.key }.toSet()

        // Порядок дня: перемешиваем вопросы, а «зерно» случайности — номер дня. В один и тот же день
        // порядок всегда один и тот же. sortedBy(key) — чтобы порядок не зависел от того, как пришёл банк
        val ordered = bank.sortedBy { it.key }.shuffled(Random(date.toEpochDay()))
        val noHard = ofTheDay || hardLately
        val allowed = ordered.filter { it.key !in skip && !(noHard && it.theme == QuestionTheme.HARD) }
        return allowed.firstOrNull { it.key !in recentKeys } ?: allowed.firstOrNull()
    }

    /** Ответы из записей дневника — история для [pick]. Свободный текст (без вопроса) не считается. */
    fun answeredIn(entries: List<DiaryEntry>): List<AnsweredQuestion> =
        entries.flatMap { entry ->
            entry.answers.mapNotNull { answer ->
                answer.questionKey?.takeIf { answer.text.isNotBlank() }?.let { AnsweredQuestion(entry.date, it) }
            }
        }
}
