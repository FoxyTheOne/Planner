package app.planner.feature.diary

import app.planner.core.domain.diary.AnsweredQuestion
import app.planner.core.domain.diary.DiaryQuestions
import app.planner.core.domain.model.DiaryAnswer
import app.planner.core.domain.model.DiaryEntry
import app.planner.core.domain.model.DiaryQuestion
import app.planner.core.domain.model.Emotion
import app.planner.core.domain.model.Energy
import app.planner.core.domain.model.Mood
import java.time.Instant
import java.time.LocalDate

/**
 * Вопрос на странице дня и ответ на него. Пустой ответ — вопрос показан, но ещё ничего не написано
 * (такой ответ не сохраняется, см. RoomDiaryRepository.save).
 */
data class PageQuestion(val key: String, val answer: String = "")

/**
 * Страница дня в том виде, в каком её сейчас видно и правят: всё, что потом станет записью дня
 * (DiaryEntry), плюс вопросы, которые показаны, но на которые ещё не ответили.
 *
 * Почему не сама DiaryEntry: в записи ответы — общим списком, и свободный текст среди них —
 * ответ без вопроса. На странице же у заметок своё поле внизу, а у вопросов — свои поля сверху.
 * Черновик хранит их раздельно, а [toEntry] собирает обратно в запись.
 *
 * @param notes раздел «Заметки» — свободный текст без вопроса.
 */
data class DiaryDraft(
    val date: LocalDate,
    val mood: Mood? = null,
    val energy: Energy? = null,
    val emotions: Set<Emotion> = emptySet(),
    val questions: List<PageQuestion> = emptyList(),
    val notes: String = "",
) {
    /** Ключи вопросов, которые уже есть на странице, — их не предлагаем второй раз. */
    val keysOnPage: Set<String> get() = questions.map { it.key }.toSet()

    /** Запись дня для сохранения: сначала ответы на вопросы, по порядку, потом заметки. */
    fun toEntry(updatedAt: Instant = Instant.now()) = DiaryEntry(
        date = date,
        mood = mood,
        energy = energy,
        emotions = emotions,
        answers = questions.map { DiaryAnswer(it.key, it.answer) } +
            listOfNotNull(notes.takeIf { it.isNotBlank() }?.let { DiaryAnswer(null, it) }),
        updatedAt = updatedAt,
    )
}

/**
 * Правила страницы дня — какие вопросы на ней стоят и что делают «↻» и «+ Ещё вопрос».
 * Чистые функции без базы и экрана: проверяются тестами (DiaryPageTest).
 *
 * Сам выбор вопроса — в DiaryQuestions.pick (повторы, трудные вопросы, вопрос дня).
 * Здесь — только то, как страница им пользуется.
 *
 * @param skipped вопросы, пролистанные кнопкой «↻» за этот показ страницы. Их не предлагаем снова,
 *   пока не пролистаны все, — тогда идём по кругу заново.
 */
object DiaryPage {

    /**
     * Страница при открытии: всё из записи дня, а если в ней ещё нет ответов на вопросы —
     * пустой вопрос дня (один и тот же, сколько ни открывай; не трудный — см. DiaryQuestions).
     *
     * @param answered история ответов для выбора вопроса (см. IDiaryRepository.answeredSince).
     */
    fun open(
        entry: DiaryEntry?,
        date: LocalDate,
        bank: List<DiaryQuestion>,
        answered: List<AnsweredQuestion>,
    ): DiaryDraft {
        val answers = entry?.answers.orEmpty()
        // mapNotNull + ?.let: у ответа есть ключ вопроса → вопрос на странице; нет ключа → это заметки
        val questions = answers.mapNotNull { a -> a.questionKey?.let { PageQuestion(it, a.text) } }
        val notes = answers.filter { it.questionKey == null }.joinToString("\n\n") { it.text }
        val shown = questions.ifEmpty {
            // ofTheDay — вопрос дня: трудных при открытии не бывает, только по «↻» или «+ Ещё вопрос»
            listOfNotNull(DiaryQuestions.pick(bank, date, answered, ofTheDay = true)?.let { PageQuestion(it.key) })
        }
        return DiaryDraft(
            date = date,
            mood = entry?.mood,
            energy = entry?.energy,
            emotions = entry?.emotions.orEmpty(),
            questions = shown,
            notes = notes,
        )
    }

    /**
     * Совпадает ли страница с записью в базе — по содержанию, без времени правки и без вопросов,
     * на которые ещё не ответили (их в базе и не бывает).
     * Нужно при возвращении на экран: совпадает — страницу не трогаем, и пролистанный «↻» вопрос
     * не сменится обратно на вопрос дня; не совпадает — запись поменяли где-то ещё, показываем её.
     */
    fun matches(entry: DiaryEntry?, draft: DiaryDraft): Boolean {
        val onPage = draft.toEntry(Instant.EPOCH).let { e -> e.copy(answers = e.answers.filter { it.text.isNotBlank() }) }
        return if (entry == null) onPage.isEmpty else entry.copy(updatedAt = Instant.EPOCH) == onPage
    }

    /** Есть ли что предложить вместо или кроме вопросов на странице — показывать ли «↻» и «+ Ещё вопрос». */
    fun hasMore(draft: DiaryDraft, bank: List<DiaryQuestion>, answered: List<AnsweredQuestion>): Boolean =
        DiaryQuestions.pick(bank, draft.date, answered, draft.keysOnPage) != null

    /**
     * «↻» у вопроса номер [index]: другой вопрос на его место. Только пока ответ пустой —
     * написанное не теряем.
     *
     * @return новая страница и новый список пролистанных; null — менять не на что.
     */
    fun refresh(
        draft: DiaryDraft,
        index: Int,
        bank: List<DiaryQuestion>,
        answered: List<AnsweredQuestion>,
        skipped: Set<String>,
    ): Pair<DiaryDraft, Set<String>>? {
        val current = draft.questions.getOrNull(index) ?: return null
        if (current.answer.isNotBlank()) return null
        val (next, nowSkipped) = next(draft, bank, answered, skipped + current.key) ?: return null
        val questions = draft.questions.toMutableList().apply { set(index, PageQuestion(next.key)) }
        return draft.copy(questions = questions) to nowSkipped
    }

    /**
     * «+ Ещё вопрос»: следующий вопрос — в конец списка вопросов.
     *
     * @return новая страница и новый список пролистанных; null — предложить нечего.
     */
    fun addQuestion(
        draft: DiaryDraft,
        bank: List<DiaryQuestion>,
        answered: List<AnsweredQuestion>,
        skipped: Set<String>,
    ): Pair<DiaryDraft, Set<String>>? {
        val (next, nowSkipped) = next(draft, bank, answered, skipped) ?: return null
        return draft.copy(questions = draft.questions + PageQuestion(next.key)) to nowSkipped
    }

    /**
     * Следующий вопрос, которого нет на странице и который не пролистан. Пролистали всё —
     * начинаем круг заново (список пролистанных — пустой), чтобы «↻» никогда не «кончался».
     */
    private fun next(
        draft: DiaryDraft,
        bank: List<DiaryQuestion>,
        answered: List<AnsweredQuestion>,
        skipped: Set<String>,
    ): Pair<DiaryQuestion, Set<String>>? {
        DiaryQuestions.pick(bank, draft.date, answered, draft.keysOnPage + skipped)?.let { return it to skipped }
        return DiaryQuestions.pick(bank, draft.date, answered, draft.keysOnPage)?.let { it to emptySet() }
    }
}
