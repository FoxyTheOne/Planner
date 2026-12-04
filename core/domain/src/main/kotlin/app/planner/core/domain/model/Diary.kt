package app.planner.core.domain.model

import java.time.Instant
import java.time.LocalDate

/**
 * Запись дневника — «страница» одного дня. Запись на день одна: открыла дневник вечером —
 * там сегодняшняя страница, в неё и дописываешь (решили 2026-12-04).
 *
 * Всё в записи — по желанию: можно ответить на вопрос и не ставить настроение, можно отметить
 * только настроение. Пустую запись (ни слова, ни отметок) не храним — см. [isEmpty].
 *
 * @param date день, к которому относится запись. Он же — её «номер»: двух записей на день не бывает.
 * @param mood настроение дня; null — не отмечали.
 * @param energy сколько было сил; null — не отмечали. Настроение и силы — разные вещи:
 *   «хорошо, но без сил» тоже бывает.
 * @param emotions слова-эмоции из готового набора ([Emotion]), сколько угодно.
 * @param answers ответы по порядку: на вопросы-подсказки и свободный текст (см. [DiaryAnswer]).
 * @param updatedAt когда запись меняли в последний раз.
 */
data class DiaryEntry(
    val date: LocalDate,
    val mood: Mood? = null,
    val energy: Energy? = null,
    val emotions: Set<Emotion> = emptySet(),
    val answers: List<DiaryAnswer> = emptyList(),
    val updatedAt: Instant = Instant.now(),
) {
    /** В записи ничего нет: ни текста, ни отметок. Такую не сохраняем, а удаляем (см. IDiaryRepository.save). */
    val isEmpty: Boolean
        get() = mood == null && energy == null && emotions.isEmpty() && answers.all { it.text.isBlank() }
}

/**
 * Один ответ в записи.
 *
 * @param questionKey на какой вопрос-подсказку это ответ ([DiaryQuestion.key]); null — свободный текст,
 *   без вопроса. Храним ключ, а не сам текст вопроса: сменится язык телефона — и вопрос над ответом
 *   покажется на новом языке. Поэтому ключи встроенных вопросов не меняют и не удаляют.
 * @param text что написали.
 */
data class DiaryAnswer(
    val questionKey: String?,
    val text: String,
)

/**
 * Настроение дня — пять ступенек, от «тяжело» до «отлично». На экране — кружки со словами
 * (решили 2026-12-04), цвета от приглушённого к тёплому, без красного: тяжёлый день — не «ошибка».
 * Порядок важен: по нему строится график ([level]).
 */
enum class Mood {
    HARD, LOW, EVEN, GOOD, GREAT;

    /** Ступенька 1–5 — для графика и полосы настроения в ленте. */
    val level: Int get() = ordinal + 1
}

/** Сколько было сил: мало, обычно, много. */
enum class Energy { LOW, NORMAL, HIGH }

/**
 * Слова-эмоции — готовый набор (решили 2026-12-04; свои слова — потом, если окажется мало).
 * Сначала приятные и спокойные, потом трудные. Трудные — такие же равноправные слова, а не «плохие»:
 * назвать чувство — уже помогает.
 */
enum class Emotion {
    CALM, JOY, GRATITUDE, INTEREST, PRIDE, TENDERNESS, HOPE, RELIEF,
    TIRED, ANXIOUS, SAD, IRRITATED, LONELY, CONFUSED, BORED, OVERWHELMED,
}

/**
 * Вопрос-подсказка дневника. Сам текст вопроса живёт в ресурсах приложения (на трёх языках);
 * здесь — только ключ и тема: этого хватает, чтобы выбрать вопрос дня (см. DiaryQuestions).
 *
 * @param key постоянный ключ вопроса — по нему ответ помнит, на что отвечали (см. [DiaryAnswer.questionKey]).
 */
data class DiaryQuestion(
    val key: String,
    val theme: QuestionTheme,
)

/**
 * Тема вопроса:
 * - [STATE] — как я сейчас («что чувствует тело?»);
 * - [GOOD] — хорошее за день, даже маленькое;
 * - [SUPPORT] — что помогло, кто поддержал, что сделать для себя;
 * - [HARD] — трудное. Такие вопросы задаём не чаще раза в несколько дней (DiaryQuestions.HARD_GAP_DAYS);
 * - [TOMORROW] — взгляд вперёд: чего хочется завтра.
 */
enum class QuestionTheme { STATE, GOOD, SUPPORT, HARD, TOMORROW }
