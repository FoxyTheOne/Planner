package app.planner.feature.diary

import androidx.annotation.StringRes
import app.planner.R
import app.planner.core.domain.model.DiaryQuestion
import app.planner.core.domain.model.QuestionTheme
import app.planner.core.domain.model.QuestionTheme.GOOD
import app.planner.core.domain.model.QuestionTheme.HARD
import app.planner.core.domain.model.QuestionTheme.STATE
import app.planner.core.domain.model.QuestionTheme.SUPPORT
import app.planner.core.domain.model.QuestionTheme.TOMORROW

/**
 * Встроенные вопросы-подсказки дневника: ключ, тема и текст (строка в ресурсах, на трёх языках).
 *
 * Почему банк здесь, а не в domain: тексты — это ресурсы Android (R.string), а domain про Android
 * не знает. Правило выбора вопроса дня (DiaryQuestions.pick) получает отсюда только ключи и темы.
 *
 * ВАЖНО: ключ вопроса записывается в базу вместе с ответом (DiaryAnswer.questionKey) — по нему над
 * старым ответом показывается его вопрос. Поэтому ключи не меняют и не удаляют. Вопрос разонравился —
 * лучше поменять его текст, оставив ключ. Добавлять новые — можно в любое время.
 *
 * Перевод — по смыслу, а не слово в слово: вопрос должен звучать естественно на каждом языке.
 */
object DiaryBank {

    /** Вопрос и его текст. */
    private class Entry(val question: DiaryQuestion, @param:StringRes val text: Int)

    private fun q(key: String, theme: QuestionTheme, @StringRes text: Int) = Entry(DiaryQuestion(key, theme), text)

    private val entries = listOf(
        // Как я сейчас
        q("state_word", STATE, R.string.diary_q_state_word),
        q("state_body", STATE, R.string.diary_q_state_body),
        q("state_weather", STATE, R.string.diary_q_state_weather),
        q("state_thought", STATE, R.string.diary_q_state_thought),
        q("state_energy", STATE, R.string.diary_q_state_energy),
        q("state_honest", STATE, R.string.diary_q_state_honest),
        // Хорошее за день — тема самая большая: такие вопросы выпадают чаще
        q("good_small", GOOD, R.string.diary_q_good_small),
        q("good_smile", GOOD, R.string.diary_q_good_smile),
        q("good_done", GOOD, R.string.diary_q_good_done),
        q("good_grateful", GOOD, R.string.diary_q_good_grateful),
        q("good_moment", GOOD, R.string.diary_q_good_moment),
        q("good_beauty", GOOD, R.string.diary_q_good_beauty),
        q("good_new", GOOD, R.string.diary_q_good_new),
        q("good_proud", GOOD, R.string.diary_q_good_proud),
        // Что поддержало
        q("support_helped", SUPPORT, R.string.diary_q_support_helped),
        q("support_person", SUPPORT, R.string.diary_q_support_person),
        q("support_self", SUPPORT, R.string.diary_q_support_self),
        q("support_rest", SUPPORT, R.string.diary_q_support_rest),
        q("support_kind", SUPPORT, R.string.diary_q_support_kind),
        q("support_friend", SUPPORT, R.string.diary_q_support_friend),
        // Трудное — не чаще раза в несколько дней (см. DiaryQuestions.HARD_GAP_DAYS)
        q("hard_heavy", HARD, R.string.diary_q_hard_heavy),
        q("hard_worry", HARD, R.string.diary_q_hard_worry),
        q("hard_letgo", HARD, R.string.diary_q_hard_letgo),
        q("hard_differently", HARD, R.string.diary_q_hard_differently),
        q("hard_unsaid", HARD, R.string.diary_q_hard_unsaid),
        // Взгляд вперёд
        q("tomorrow_wait", TOMORROW, R.string.diary_q_tomorrow_wait),
        q("tomorrow_one", TOMORROW, R.string.diary_q_tomorrow_one),
        q("tomorrow_gentle", TOMORROW, R.string.diary_q_tomorrow_gentle),
        q("tomorrow_skip", TOMORROW, R.string.diary_q_tomorrow_skip),
        q("tomorrow_week", TOMORROW, R.string.diary_q_tomorrow_week),
    )

    /** Все встроенные вопросы — для DiaryQuestions.pick. */
    val questions: List<DiaryQuestion> = entries.map { it.question }

    private val textByKey = entries.associate { it.question.key to it.text }

    /** Текст вопроса по ключу; null — такого вопроса нет (например, ключ из копии более новой версии). */
    @StringRes
    fun textOf(key: String): Int? = textByKey[key]
}
