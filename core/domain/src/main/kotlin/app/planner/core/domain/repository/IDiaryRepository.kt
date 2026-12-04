package app.planner.core.domain.repository

import app.planner.core.domain.diary.AnsweredQuestion
import app.planner.core.domain.model.DiaryEntry
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Что приложение умеет делать с дневником. Реализация — `RoomDiaryRepository` в модуле `data`.
 * Запись одна на день, поэтому день — её «адрес»: найти, сохранить, удалить — по дате.
 */
interface IDiaryRepository {
    /** Запись дня [date]; null — в этот день ничего не записано. Обновляется сама. */
    fun observeEntry(date: LocalDate): Flow<DiaryEntry?>

    /** Все записи, от новых к старым, — для ленты. Обновляется сама. */
    fun observeEntries(): Flow<List<DiaryEntry>>

    /**
     * Сохранить запись дня целиком (она заменяет прежнюю запись этого дня).
     * Пустую запись ([DiaryEntry.isEmpty]) не храним — вместо сохранения она удаляется.
     */
    suspend fun save(entry: DiaryEntry)

    /** Удалить запись дня [date] вместе с ответами. */
    suspend fun delete(date: LocalDate)

    /** На какие вопросы отвечали с [from] — история для выбора вопроса дня (DiaryQuestions.pick). */
    suspend fun answeredSince(from: LocalDate): List<AnsweredQuestion>
}
