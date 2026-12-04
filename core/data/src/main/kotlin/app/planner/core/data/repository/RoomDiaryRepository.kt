package app.planner.core.data.repository

import androidx.room.withTransaction
import app.planner.core.data.db.PlannerDatabase
import app.planner.core.data.db.answerEntities
import app.planner.core.data.db.toDomain
import app.planner.core.data.db.toEntity
import app.planner.core.domain.diary.AnsweredQuestion
import app.planner.core.domain.model.DiaryEntry
import app.planner.core.domain.repository.IDiaryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Хранилище дневника поверх Room: запись дня — в таблице `diary_entries`, её ответы —
 * в `diary_answers` (см. `DiaryEntities.kt`).
 */
@Singleton
class RoomDiaryRepository @Inject constructor(
    private val db: PlannerDatabase,
) : IDiaryRepository {

    private val dao = db.diaryDao()

    override fun observeEntry(date: LocalDate): Flow<DiaryEntry?> =
        dao.observe(date).map { it?.toDomain() }

    override fun observeEntries(): Flow<List<DiaryEntry>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    /**
     * Запись заменяется целиком: старые ответы дня стираются, новые пишутся по порядку.
     * Так проще, чем искать, какой ответ поменялся, — ответов в дне немного.
     * Всё в одной транзакции: запись не останется «без ответов», если что-то пойдёт не так.
     */
    override suspend fun save(entry: DiaryEntry) = db.withTransaction {
        // Пустые ответы (вопрос показали, но ничего не написали) не храним
        val withText = entry.copy(answers = entry.answers.filter { it.text.isNotBlank() })
        if (withText.isEmpty) {
            // Стёрли всё — записи дня больше нет (ответы удалятся вместе с ней)
            dao.delete(entry.date)
        } else {
            dao.upsert(withText.toEntity())
            dao.deleteAnswers(entry.date)
            dao.insertAnswers(withText.answerEntities())
        }
    }

    override suspend fun delete(date: LocalDate) = dao.delete(date)

    override suspend fun answeredSince(from: LocalDate): List<AnsweredQuestion> =
        // questionKey!! — запрос уже отобрал только ответы на вопросы (questionKey IS NOT NULL)
        dao.getAnsweredSince(from).map { AnsweredQuestion(it.date, it.questionKey!!) }
}
