package app.planner.feature.diary

import app.planner.core.domain.model.DiaryEntry
import java.time.LocalDate
import java.time.YearMonth

/**
 * Отрывок текста для карточки в ленте.
 *
 * @param text что показать (при поиске — начиная недалеко от найденного, с «…» в начале).
 * @param matches где в [text] найденное — эти места карточка подсвечивает.
 */
data class Snippet(val text: String, val matches: List<IntRange> = emptyList())

/**
 * Правила ленты дневника — без экрана и без базы, поэтому их легко проверить тестами (DiaryFeedTest).
 */
object DiaryFeed {

    /** Сколько знаков оставить перед найденным, когда отрывок начинается не с начала текста. */
    private const val LEAD = 30

    /**
     * Записи, в которых есть [query]; пустой запрос — все записи.
     *
     * Ищем без учёта регистра и не различая «е» и «ё»: «еще» найдёт «ещё» — так почти все и набирают.
     *
     * @param searchText весь текст записи, в котором ищем: ответы, вопросы, слова настроения и эмоций.
     *   Слова и вопросы зависят от языка приложения, поэтому текст собирает экран (у него есть ресурсы).
     */
    fun search(entries: List<DiaryEntry>, query: String, searchText: (DiaryEntry) -> String): List<DiaryEntry> {
        val q = fold(query.trim())
        if (q.isEmpty()) return entries
        return entries.filter { fold(searchText(it)).contains(q) }
    }

    /**
     * Текст записи для карточки: ответы и заметки подряд, через « · ».
     * Переносы строк и лишние пробелы — в один пробел: в карточке всего несколько строк, пустые строки
     * между абзацами съели бы их.
     */
    fun text(entry: DiaryEntry): String =
        entry.answers
            .map { it.text.replace(WHITESPACE, " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")

    /**
     * Отрывок [text] для карточки. Без поиска — текст с начала. При поиске — так, чтобы найденное
     * попало в первые строки карточки: если оно далеко от начала, отрывок начинается с «…»
     * и с начала слова незадолго до найденного. Все совпадения в отрывке отмечены ([Snippet.matches]).
     */
    fun snippet(text: String, query: String): Snippet {
        val q = fold(query.trim())
        if (q.isEmpty()) return Snippet(text)
        val first = fold(text).indexOf(q)
        if (first < 0) return Snippet(text)
        val shown = if (first <= LEAD) {
            text
        } else {
            // С начала слова: ищем пробел перед местом «за LEAD знаков до найденного»
            val from = text.lastIndexOf(' ', first - LEAD).let { if (it < 0) first - LEAD else it + 1 }
            "…" + text.substring(from)
        }
        return Snippet(shown, matchesOf(shown, q))
    }

    /** Записи по месяцам — для заголовков «Декабрь», «Ноябрь 2025». Порядок записей сохраняется. */
    fun byMonth(entries: List<DiaryEntry>): List<Pair<YearMonth, List<DiaryEntry>>> =
        entries.groupBy { YearMonth.from(it.date) }.toList()

    /**
     * Запись ровно год назад от [day]; null — в тот день не писали.
     * Для 29 февраля «год назад» — 28 февраля: так считает LocalDate.minusYears.
     */
    fun yearAgo(entries: List<DiaryEntry>, day: LocalDate): DiaryEntry? {
        val date = day.minusYears(1)
        return entries.firstOrNull { it.date == date }
    }

    /** Все места, где в [text] встречается [folded] (уже приведённый через [fold]). */
    private fun matchesOf(text: String, folded: String): List<IntRange> {
        val haystack = fold(text)
        val found = mutableListOf<IntRange>()
        var at = haystack.indexOf(folded)
        while (at >= 0) {
            found += at until at + folded.length
            at = haystack.indexOf(folded, at + folded.length)
        }
        return found
    }

    /**
     * Текст для сравнения: маленькие буквы, «ё» → «е». Длина не меняется (буква за букву) —
     * поэтому место, найденное в приведённом тексте, — то же место и в исходном.
     */
    private fun fold(s: String): String = buildString(s.length) {
        for (c in s) {
            val lower = c.lowercaseChar()
            append(if (lower == 'ё') 'е' else lower)
        }
    }

    private val WHITESPACE = Regex("\\s+")
}
