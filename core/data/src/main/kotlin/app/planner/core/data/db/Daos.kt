package app.planner.core.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalTime

/**
 * DAO (Data Access Object) — «пульт» таблицы задач.
 *
 * Мы только описываем интерфейс и пишем SQL в аннотациях `@Query`,
 * а Room при сборке сам генерирует код, который эти запросы выполняет.
 * Ошибка в SQL (например, опечатка в имени колонки) поймается ещё при компиляции.
 *
 * - Функции, возвращающие `Flow`, — «подписки»: Room пришлёт новый результат при каждом изменении таблицы.
 * - `suspend`-функции — разовые операции, их вызывают из корутин.
 * - `:today`, `:listId` в запросе — это параметры функции с тем же именем.
 * - Даты хранятся числами (см. [Converters]), поэтому `date < :today` сравнивает их правильно.
 */
@Dao
interface TaskDao {

    // Внутри дня: сначала задачи со временем по порядку, потом остальные по времени создания.
    // «time IS NULL» даёт 0 для задач со временем и 1 для остальных — так они уходят вниз.
    // Пропущенные дни повторений (SKIPPED) в плане не показываем: «в этот раз не делаем»
    @Query(
        """
        SELECT * FROM tasks WHERE date BETWEEN :from AND :to AND status != 'SKIPPED'
        ORDER BY date, time IS NULL, time, createdAt
        """,
    )
    fun observeBetween(from: LocalDate, to: LocalDate): Flow<List<TaskEntity>>

    // Хвосты: открытые задачи с датой в прошлом. События с точным временем и дни повторений
    // (ruleId не пустой) сюда не попадают — повторение не копится, а просто приходит снова
    @Query("SELECT * FROM tasks WHERE status = 'OPEN' AND date < :today AND time IS NULL AND ruleId IS NULL ORDER BY date DESC")
    fun observeOverdue(today: LocalDate): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE status = 'OPEN' AND date < :today AND time IS NULL AND ruleId IS NULL")
    suspend fun getOverdue(today: LocalDate): List<TaskEntity>

    // Дни повторений, с которыми что-то сделали, — по дню правила (occurrenceDate), а не по дате в плане
    @Query("SELECT * FROM tasks WHERE ruleId IS NOT NULL AND occurrenceDate BETWEEN :from AND :to")
    fun observeOccurrenceTasks(from: LocalDate, to: LocalDate): Flow<List<TaskEntity>>

    // Все дни одного правила, ставшие задачами (сделанные, перенесённые, пропущенные)
    @Query("SELECT * FROM tasks WHERE ruleId = :ruleId")
    suspend fun getOfRule(ruleId: Long): List<TaskEntity>

    @Query("DELETE FROM tasks WHERE ruleId = :ruleId")
    suspend fun deleteOfRule(ruleId: Long)

    // Задачи-подготовки к дням «раз в год» — все, и сделанные, и пропущенные: по ним видно, какие уже созданы
    @Query("SELECT * FROM tasks WHERE prepRuleId IS NOT NULL")
    suspend fun getPrep(): List<TaskEntity>

    // Задачи «следующий раз» повторения «после выполнения» — тоже все, по ним видно, когда делали в последний раз
    @Query("SELECT * FROM tasks WHERE afterRuleId = :ruleId")
    suspend fun getAfterDone(ruleId: Long): List<TaskEntity>

    // Шаги целей. Порядок для экрана считает orderedSteps (domain): там учитываются этапы
    @Query("SELECT * FROM tasks WHERE goalId = :goalId ORDER BY createdAt")
    fun observeByGoal(goalId: Long): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE goalId IS NOT NULL ORDER BY createdAt")
    fun observeGoalSteps(): Flow<List<TaskEntity>>

    @Query("DELETE FROM tasks WHERE goalId = :goalId")
    suspend fun deleteByGoal(goalId: Long)

    // Задачи, о которых надо напоминать: открытые, с датой и с напоминанием (любого из двух видов)
    @Query(
        """
        SELECT * FROM tasks WHERE status = 'OPEN' AND date IS NOT NULL
        AND (reminderMinutesBefore IS NOT NULL OR reminderAt IS NOT NULL)
        """,
    )
    fun observeWithReminders(): Flow<List<TaskEntity>>

    // Задачи одного списка: сначала то, что ещё ждёт своего часа, запланированные — внизу, по дате
    // Дни повторений (ruleId) в списках не показываем: это не дела «когда-нибудь», а дни правила
    @Query("SELECT * FROM tasks WHERE listId = :listId AND status = 'OPEN' AND ruleId IS NULL ORDER BY date IS NOT NULL, date, createdAt")
    fun observeByList(listId: Long): Flow<List<TaskEntity>>

    // Все открытые задачи — для поиска в оглавлении списков (фильтр по тексту делаем в Kotlin:
    // SQLite умеет сравнивать без учёта регистра только латиницу, а у нас кириллица)
    // Шаги целей (goalId) тоже не ищем: они живут в целях, а не в списках
    @Query("SELECT * FROM tasks WHERE status = 'OPEN' AND ruleId IS NULL AND goalId IS NULL ORDER BY createdAt DESC")
    fun observeOpen(): Flow<List<TaskEntity>>

    // Сколько открытых задач в каждом списке — счётчики в оглавлении
    @Query("SELECT listId, COUNT(*) AS count FROM tasks WHERE status = 'OPEN' AND listId IS NOT NULL AND ruleId IS NULL GROUP BY listId")
    fun observeOpenCounts(): Flow<List<ListCount>>

    // Всё открытое без даты — кандидаты для шторки «Из списков» и лотка планирования
    @Query("SELECT * FROM tasks WHERE date IS NULL AND status = 'OPEN' ORDER BY createdAt DESC")
    fun observeUnscheduled(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): TaskEntity?

    /** Место задачи в списке / в дне — после перетаскивания (см. RoomTaskRepository.setListOrder, setDayOrder). */
    @Query("UPDATE tasks SET listPosition = :position WHERE id = :id")
    suspend fun setListPosition(id: Long, position: Int)

    @Query("UPDATE tasks SET dayPosition = :position WHERE id = :id")
    suspend fun setDayPosition(id: Long, position: Int)

    // @Upsert = insert или update: если строки с таким id нет — вставит, есть — обновит
    @Upsert
    suspend fun addOrUpdate(task: TaskEntity): Long

    @Upsert
    suspend fun upsertAll(tasks: List<TaskEntity>)

    @Delete
    suspend fun delete(task: TaskEntity)

    // --- Для резервной копии ---

    @Query("SELECT * FROM tasks")
    suspend fun getAll(): List<TaskEntity>

    @Insert
    suspend fun insertAll(tasks: List<TaskEntity>)

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()

    // --- Переезды между списками ---

    @Query("UPDATE tasks SET listId = :toListId WHERE listId = :fromListId")
    suspend fun moveToList(fromListId: Long, toListId: Long)

    // Шаги целей без списка — не «потерянные»: их место в цели, во «Входящие» их не переносим
    @Query("UPDATE tasks SET listId = :toListId WHERE listId IS NULL AND goalId IS NULL")
    suspend fun moveOrphansToList(toListId: Long)
}

/** Результат подсчёта: в списке [listId] столько-то открытых задач. */
data class ListCount(val listId: Long, val count: Int)

/**
 * DAO таблицы списков. Списки идут в порядке, в котором их создали,
 * а служебный «Без списка» (isInbox) — последним.
 */
@Dao
interface TaskListDao {
    @Query("SELECT * FROM task_lists ORDER BY isInbox, position, id")
    fun observeAll(): Flow<List<TaskListEntity>>

    /** Место списка в ряду — после перетаскивания на экране «Списки» (см. RoomTaskListRepository.reorder). */
    @Query("UPDATE task_lists SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("SELECT id FROM task_lists WHERE isInbox = 1 LIMIT 1")
    suspend fun inboxId(): Long?

    @Upsert
    suspend fun upsert(list: TaskListEntity): Long

    @Delete
    suspend fun delete(list: TaskListEntity)

    // --- Для резервной копии ---

    @Query("SELECT * FROM task_lists")
    suspend fun getAll(): List<TaskListEntity>

    @Insert
    suspend fun insertAll(lists: List<TaskListEntity>)

    @Query("DELETE FROM task_lists")
    suspend fun deleteAll()
}

/** DAO таблицы правил повторения. */
@Dao
interface RecurrenceRuleDao {
    // По месту в ряду (как расставил человек), при равном месте — по порядку создания
    @Query("SELECT * FROM recurrence_rules ORDER BY position, id")
    fun observeAll(): Flow<List<RecurrenceRuleEntity>>

    @Query("SELECT * FROM recurrence_rules WHERE id = :id")
    suspend fun get(id: Long): RecurrenceRuleEntity?

    @Upsert
    suspend fun upsert(rule: RecurrenceRuleEntity): Long

    // Список целиком — одной транзакцией (как у шагов цели): новый порядок записывается весь сразу
    @Upsert
    suspend fun upsertAll(rules: List<RecurrenceRuleEntity>)

    @Query("DELETE FROM recurrence_rules WHERE id = :id")
    suspend fun delete(id: Long)

    // --- Для резервной копии ---

    @Query("SELECT * FROM recurrence_rules")
    suspend fun getAll(): List<RecurrenceRuleEntity>

    @Insert
    suspend fun insertAll(rules: List<RecurrenceRuleEntity>)

    @Query("DELETE FROM recurrence_rules")
    suspend fun deleteAll()
}

/**
 * DAO целей и их этапов. Одна «пара» таблиц — один DAO: этап без цели не бывает,
 * и работают с ними всегда вместе (экран цели, бэкап).
 *
 * Шаги целей — это задачи, они в [TaskDao].
 */
@Dao
interface GoalDao {
    // Сначала цели в работе, потом достигнутые (achievedOn IS NOT NULL даёт 0 или 1 — как с time IS NULL)
    @Query("SELECT * FROM goals ORDER BY achievedOn IS NOT NULL, position, id")
    fun observeGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals WHERE id = :id")
    fun observeGoal(id: Long): Flow<GoalEntity?>

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun getGoal(id: Long): GoalEntity?

    @Upsert
    suspend fun upsertGoal(goal: GoalEntity): Long

    /** Место цели в ряду — после перетаскивания на экране «Цели». */
    @Query("UPDATE goals SET position = :position WHERE id = :id")
    suspend fun setGoalPosition(id: Long, position: Int)

    /** Место этапа в цели — кнопки «Выше» и «Ниже» в окне этапа. */
    @Query("UPDATE goal_stages SET position = :position WHERE id = :id")
    suspend fun setStagePosition(id: Long, position: Int)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun deleteGoal(id: Long)

    @Query("SELECT * FROM goal_stages WHERE goalId = :goalId ORDER BY position, id")
    fun observeStages(goalId: Long): Flow<List<GoalStageEntity>>

    @Query("SELECT * FROM goal_stages ORDER BY goalId, position, id")
    fun observeAllStages(): Flow<List<GoalStageEntity>>

    @Upsert
    suspend fun upsertStage(stage: GoalStageEntity): Long

    @Query("DELETE FROM goal_stages WHERE id = :id")
    suspend fun deleteStage(id: Long)

    // --- Для резервной копии ---

    @Query("SELECT * FROM goals")
    suspend fun getAllGoals(): List<GoalEntity>

    @Query("SELECT * FROM goal_stages")
    suspend fun getAllStages(): List<GoalStageEntity>

    @Insert
    suspend fun insertGoals(goals: List<GoalEntity>)

    @Insert
    suspend fun insertStages(stages: List<GoalStageEntity>)

    // Этапы удалятся сами вместе с целями (CASCADE)
    @Query("DELETE FROM goals")
    suspend fun deleteAll()
}

/**
 * «Пульт» лекарств и отметок «принято» (таблицы `medications` и `doses_taken`).
 * Одна DAO на обе таблицы: отметки без лекарств не живут, и работают с ними всегда вместе.
 */
@Dao
interface MedicationDao {
    // По месту в списке (как расставили), при равном месте — по порядку создания
    @Query("SELECT * FROM medications ORDER BY position, id")
    fun observeAll(): Flow<List<MedicationEntity>>

    @Query("SELECT * FROM medications WHERE id = :id")
    suspend fun get(id: Long): MedicationEntity?

    @Upsert
    suspend fun upsert(medication: MedicationEntity): Long

    // Новый порядок — весь список одной транзакцией
    @Upsert
    suspend fun upsertAll(medications: List<MedicationEntity>)

    // Отметки удалятся сами (CASCADE)
    @Query("DELETE FROM medications WHERE id = :id")
    suspend fun delete(id: Long)

    // --- Отметки «принято» ---

    @Query("SELECT * FROM doses_taken WHERE date BETWEEN :from AND :to")
    fun observeTaken(from: LocalDate, to: LocalDate): Flow<List<DoseTakenEntity>>

    @Query("SELECT * FROM doses_taken WHERE medicationId = :medicationId AND date >= :from")
    suspend fun getTaken(medicationId: Long, from: LocalDate): List<DoseTakenEntity>

    // IGNORE — приём уже отмечен (та же тройка «лекарство + день + время»): оставить первую отметку,
    // а не падать. Так двойное нажатие (на экране и в уведомлении) ничего не ломает
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTaken(taken: DoseTakenEntity)

    @Query("DELETE FROM doses_taken WHERE medicationId = :medicationId AND date = :date AND time = :time")
    suspend fun deleteTaken(medicationId: Long, date: LocalDate, time: LocalTime)

    // --- Для резервной копии ---

    @Query("SELECT * FROM medications")
    suspend fun getAll(): List<MedicationEntity>

    @Query("SELECT * FROM doses_taken")
    suspend fun getAllTaken(): List<DoseTakenEntity>

    @Insert
    suspend fun insertAll(medications: List<MedicationEntity>)

    @Insert
    suspend fun insertAllTaken(taken: List<DoseTakenEntity>)

    // Отметки удалятся вместе с лекарствами (CASCADE)
    @Query("DELETE FROM medications")
    suspend fun deleteAll()
}

/**
 * «Пульт» дневника (таблицы `diary_entries` и `diary_answers`).
 * Одна DAO на обе таблицы: ответы без записи дня не живут, и работают с ними всегда вместе.
 *
 * @Transaction у запросов, которые возвращают запись вместе с ответами: Room читает две таблицы,
 * и между двумя чтениями никто не должен успеть их поменять (см. DiaryEntryWithAnswers).
 */
@Dao
interface DiaryDao {
    @Transaction
    @Query("SELECT * FROM diary_entries WHERE date = :date")
    fun observe(date: LocalDate): Flow<DiaryEntryWithAnswers?>

    // Лента — от новых записей к старым
    @Transaction
    @Query("SELECT * FROM diary_entries ORDER BY date DESC")
    fun observeAll(): Flow<List<DiaryEntryWithAnswers>>

    @Upsert
    suspend fun upsert(entry: DiaryEntryEntity)

    @Insert
    suspend fun insertAnswers(answers: List<DiaryAnswerEntity>)

    @Query("DELETE FROM diary_answers WHERE date = :date")
    suspend fun deleteAnswers(date: LocalDate)

    // Ответы удалятся сами (CASCADE)
    @Query("DELETE FROM diary_entries WHERE date = :date")
    suspend fun delete(date: LocalDate)

    // Ответы на вопросы (не свободный текст) с дня from — история для выбора вопроса дня.
    // Пустые ответы не считаются: вопрос не задан, если на него ничего не написали
    @Query("SELECT * FROM diary_answers WHERE date >= :from AND questionKey IS NOT NULL AND trim(text) != ''")
    suspend fun getAnsweredSince(from: LocalDate): List<DiaryAnswerEntity>

    // --- Для резервной копии ---

    @Query("SELECT * FROM diary_entries")
    suspend fun getAll(): List<DiaryEntryEntity>

    @Query("SELECT * FROM diary_answers")
    suspend fun getAllAnswers(): List<DiaryAnswerEntity>

    @Insert
    suspend fun insertAll(entries: List<DiaryEntryEntity>)

    // Ответы удалятся вместе с записями (CASCADE)
    @Query("DELETE FROM diary_entries")
    suspend fun deleteAll()
}
