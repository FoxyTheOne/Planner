package app.planner.core.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import app.planner.core.domain.model.DiaryAnswer
import app.planner.core.domain.model.DiaryEntry
import app.planner.core.domain.model.Emotion
import app.planner.core.domain.model.Energy
import app.planner.core.domain.model.Mood
import java.time.Instant
import java.time.LocalDate

/**
 * Строка таблицы `diary_entries` — запись дневника за день (см. доменную DiaryEntry), без ответов:
 * ответы — в своей таблице `diary_answers`.
 *
 * Первичный ключ — сама дата: запись на день одна, и база не даст завести вторую.
 *
 * @param mood / [energy] — название варианта (HARD…GREAT, LOW / NORMAL / HIGH) или null — не отмечали.
 *   Текстом, а не числом: так строку можно прочитать глазами, и порядок вариантов можно менять.
 * @param emotions слова-эмоции через запятую: «CALM,GRATITUDE». Пусто — не отмечали.
 *   Список внутри строки, а не отдельная таблица: по одной эмоции мы не ищем.
 */
@Entity(tableName = "diary_entries")
data class DiaryEntryEntity(
    @PrimaryKey val date: LocalDate,
    val mood: String?,
    val energy: String?,
    val emotions: String,
    val updatedAt: Instant,
)

/**
 * Строка таблицы `diary_answers` — один ответ в записи дня (см. доменный DiaryAnswer).
 *
 * Ответы — отдельная таблица, а не JSON внутри записи: потом по ним будет поиск по ленте.
 * Удалили запись дня — её ответы удаляются вместе с ней (CASCADE). Индекс по [date] —
 * запись всегда читают вместе с её ответами, по дате.
 *
 * @param position место ответа на странице дня: 0, 1, 2…
 * @param questionKey ключ вопроса-подсказки; null — свободный текст.
 */
@Entity(
    tableName = "diary_answers",
    foreignKeys = [
        ForeignKey(
            entity = DiaryEntryEntity::class,
            parentColumns = ["date"],
            childColumns = ["date"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("date")],
)
data class DiaryAnswerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val position: Int,
    val questionKey: String?,
    val text: String,
)

/**
 * Запись дня вместе с её ответами — Room собирает её сам из двух таблиц:
 * - `@Embedded` — колонки записи «вкладываются» в этот класс как есть;
 * - `@Relation` — «и ещё все строки diary_answers, у которых date такая же, как у записи».
 * Запросы, которые возвращают такой класс, помечаются @Transaction (см. DiaryDao):
 * Room читает две таблицы, и между двумя чтениями никто не должен успеть их поменять.
 */
data class DiaryEntryWithAnswers(
    @Embedded val entry: DiaryEntryEntity,
    @Relation(parentColumn = "date", entityColumn = "date")
    val answers: List<DiaryAnswerEntity>,
)

fun DiaryEntry.toEntity() = DiaryEntryEntity(
    date = date,
    mood = mood?.name,
    energy = energy?.name,
    // sorted — порядок в строке всегда один и тот же, как в наборе слов
    emotions = emotions.sorted().joinToString(",") { it.name },
    updatedAt = updatedAt,
)

/** Ответы записи — строками таблицы, по порядку (место = номер в списке). */
fun DiaryEntry.answerEntities() = answers.mapIndexed { index, answer ->
    DiaryAnswerEntity(date = date, position = index, questionKey = answer.questionKey, text = answer.text)
}

fun DiaryEntryWithAnswers.toDomain() = DiaryEntry(
    date = entry.date,
    // Неизвестное значение (например, после отката версии) — «не отмечали», а не падение
    mood = entry.mood?.let { runCatching { Mood.valueOf(it) }.getOrNull() },
    energy = entry.energy?.let { runCatching { Energy.valueOf(it) }.getOrNull() },
    emotions = emotionsFromText(entry.emotions),
    // Room не обещает порядок строк из @Relation — сортируем сами
    answers = answers.sortedBy { it.position }.map { DiaryAnswer(it.questionKey, it.text) },
    updatedAt = entry.updatedAt,
)

/** «CALM,GRATITUDE» → набор эмоций. Неизвестные слова пропускаем. */
internal fun emotionsFromText(text: String): Set<Emotion> =
    text.split(",").filter { it.isNotBlank() }
        .mapNotNull { runCatching { Emotion.valueOf(it) }.getOrNull() }
        .toSet()
