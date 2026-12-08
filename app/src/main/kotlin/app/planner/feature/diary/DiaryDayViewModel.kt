package app.planner.feature.diary

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.planner.common.TodayClock
import app.planner.core.domain.diary.AnsweredQuestion
import app.planner.core.domain.diary.DiaryDay
import app.planner.core.domain.diary.DiaryQuestions
import app.planner.core.domain.model.Emotion
import app.planner.core.domain.model.Energy
import app.planner.core.domain.model.Mood
import app.planner.core.domain.repository.IDiaryRepository
import app.planner.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject

/**
 * Состояние страницы дня в дневнике.
 *
 * @param draft то, что сейчас на странице (см. DiaryDraft).
 * @param today «сегодня» по календарю — чтобы ночью понять, вчерашняя ли запись открыта.
 * @param night сейчас ночь (до 5 утра): дневник открыл вчерашний день, и можно перейти на сегодняшний.
 * @param hasMoreQuestions есть ли ещё вопросы — показывать ли «↻» и «+ Ещё вопрос».
 * @param loaded запись дня прочитана из базы. До этого страницу не рисуем: иначе на миг мелькнула бы
 *   пустая страница, а правки в ней потерялись бы.
 * @param fixedDay страница открыта из ленты на конкретный день — он не меняется ни ночью,
 *   ни на следующий день, а кнопок «Перейти на сегодня» нет.
 */
data class DiaryDayUiState(
    val draft: DiaryDraft,
    val today: LocalDate,
    val night: Boolean = false,
    val hasMoreQuestions: Boolean = false,
    val loaded: Boolean = false,
    val fixedDay: Boolean = false,
)

/**
 * ViewModel страницы дня в дневнике. Запись сохраняется сама — кнопки «Сохранить» нет.
 *
 * Как устроено сохранение. Страница — черновик (DiaryDraft) здесь, в памяти. Каждая правка меняет
 * черновик сразу (экран откликается мгновенно), а в базу он пишется чуть позже:
 * - нажатия (настроение, силы, эмоции) — сразу;
 * - текст — через [TYPING_PAUSE_MS] после последней буквы, а не на каждую букву.
 * Запись в базе заменяется целиком, поэтому неважно, сколько правок накопилось, — пишем последнюю.
 * Ушли с экрана или свернули приложение — дописываем сразу ([saveNow]), не дожидаясь паузы.
 *
 * Почему черновик не «подписан» на базу, как другие экраны: база присылала бы обратно то, что мы
 * только что записали, — и курсор в поле прыгал бы, а буквы, набранные за это время, терялись.
 * Поэтому запись дня читается один раз — при открытии (и при возвращении на экран, см. [onResume]).
 *
 * Один и тот же экран — и сегодняшняя страница (вкладка «Дневник»), и страница прошлого дня
 * из ленты. Какой день открыть, видно по адресу экрана: в "diary/day/20720" день есть
 * ([Routes.ARG_EPOCH_DAY], достаём через [SavedStateHandle]), в "diary" — нет, значит сегодня.
 */
@HiltViewModel
class DiaryDayViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val diary: IDiaryRepository,
    private val todayClock: TodayClock,
) : ViewModel() {

    private val bank = DiaryBank.questions

    /** День из адреса экрана; null — сегодняшняя страница, день выбирается по часам (DiaryDay). */
    private val fixedDate: LocalDate? = savedStateHandle.get<Long>(Routes.ARG_EPOCH_DAY)?.let(LocalDate::ofEpochDay)

    // Сама запись читается в onResume — он случается и при первом показе экрана
    private val _state = MutableStateFlow(
        LocalDateTime.now(todayClock.clock).let { now ->
            DiaryDayUiState(
                draft = DiaryDraft(fixedDate ?: DiaryDay.of(now)),
                today = now.toLocalDate(),
                night = fixedDate == null && DiaryDay.isNight(now.toLocalTime()),
                fixedDay = fixedDate != null,
            )
        },
    )
    val state: StateFlow<DiaryDayUiState> = _state.asStateFlow()

    /** История ответов — для выбора вопроса. Читается вместе с записью дня. */
    private var answered: List<AnsweredQuestion> = emptyList()

    /** Пролистанные кнопкой «↻» вопросы (см. DiaryPage). */
    private var skipped: Set<String> = emptySet()

    /** Есть правки, которые ещё не записаны в базу. */
    private var dirty = false

    /** Отложенное сохранение текста; новая буква его отменяет и откладывает заново. */
    private var saveJob: Job? = null

    /** Чтение записи; повторное открытие отменяет прежнее, ещё не законченное. */
    private var loadJob: Job? = null

    /**
     * Экран снова на виду (открыли вкладку, вернулись в приложение). Проверяем, какой теперь день:
     * приложение могло пролежать свёрнутым до следующего вечера — тогда открываем новую запись.
     * Ночью выбранный день (вчера или сегодня) не трогаем — его выбирают кнопкой на странице.
     * День тот же — перечитываем запись: её могли поменять, например восстановив резервную копию.
     * Страница прошлого дня из ленты ([fixedDate]) день не меняет — только перечитывает запись.
     */
    fun onResume() {
        val now = LocalDateTime.now(todayClock.clock)
        val today = now.toLocalDate()
        if (fixedDate != null) {
            _state.value = _state.value.copy(today = today)
            load(fixedDate)
            return
        }
        val night = DiaryDay.isNight(now.toLocalTime())
        val shown = _state.value.draft.date
        val keep = night && (shown == today || shown == today.minusDays(1))
        _state.value = _state.value.copy(today = today, night = night)
        load(if (keep) shown else DiaryDay.of(now))
    }

    /** Ночью: перейти на сегодняшнюю запись или вернуться ко вчерашней. */
    fun showDay(date: LocalDate) {
        if (date != _state.value.draft.date) load(date)
    }

    /** Настроение: нажали выбранное ещё раз — отметка снимается (всё в записи необязательно). */
    fun setMood(mood: Mood) = edit { it.copy(mood = if (it.mood == mood) null else mood) }

    /** Силы — так же, как настроение. */
    fun setEnergy(energy: Energy) = edit { it.copy(energy = if (it.energy == energy) null else energy) }

    fun toggleEmotion(emotion: Emotion) =
        edit { it.copy(emotions = if (emotion in it.emotions) it.emotions - emotion else it.emotions + emotion) }

    fun setAnswer(index: Int, text: String) = edit(TYPING_PAUSE_MS) { draft ->
        draft.copy(questions = draft.questions.mapIndexed { i, q -> if (i == index) q.copy(answer = text) else q })
    }

    fun setNotes(text: String) = edit(TYPING_PAUSE_MS) { it.copy(notes = text) }

    /** «↻» у вопроса: другой вопрос. В базу ничего не пишем — пустой вопрос там и не хранится. */
    fun refreshQuestion(index: Int) {
        val (draft, nowSkipped) =
            DiaryPage.refresh(_state.value.draft, index, bank, answered, skipped) ?: return
        skipped = nowSkipped
        show(draft)
    }

    /** «+ Ещё вопрос». */
    fun addQuestion() {
        val (draft, nowSkipped) = DiaryPage.addQuestion(_state.value.draft, bank, answered, skipped) ?: return
        skipped = nowSkipped
        show(draft)
    }

    /** Дописать в базу сразу, не дожидаясь паузы в наборе: уходим с экрана. */
    fun saveNow() {
        if (!dirty) return
        saveJob?.cancel()
        saveJob = viewModelScope.launch { save() }
    }

    /**
     * ViewModel уничтожается (её экран закрыли насовсем). viewModelScope уже отменён, поэтому
     * несохранённое дописываем в отдельной короткой корутине — как в ReminderReceiver.
     */
    override fun onCleared() {
        if (dirty) {
            val entry = _state.value.draft.toEntry()
            CoroutineScope(Dispatchers.IO).launch { diary.save(entry) }
        }
    }

    /**
     * Открыть запись дня [date]: сперва дописать несохранённое, потом прочитать.
     * Тот же день, и в базе то же, что на странице, — страницу оставляем как есть
     * (с пролистанными и пустыми вопросами). Иначе — открываем запись заново.
     */
    private fun load(date: LocalDate) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            saveJob?.cancel()
            save()
            val entry = diary.observeEntry(date).first()
            answered = diary.answeredSince(date.minusDays(DiaryQuestions.REPEAT_GAP_DAYS.toLong()))
            val current = _state.value
            val sameDay = current.loaded && current.draft.date == date
            // dirty — успели что-то набрать, пока читали: набранное не затираем
            if (sameDay && (dirty || DiaryPage.matches(entry, current.draft))) {
                show(current.draft)
            } else {
                skipped = emptySet()
                show(DiaryPage.open(entry, date, bank, answered))
            }
            _state.value = _state.value.copy(loaded = true)
        }
    }

    /** Правка страницы: черновик меняется сразу, в базу — через [delayMs]. */
    private fun edit(delayMs: Long = 0, change: (DiaryDraft) -> DiaryDraft) {
        if (!_state.value.loaded) return
        show(change(_state.value.draft))
        dirty = true
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(delayMs)
            save()
        }
    }

    private fun show(draft: DiaryDraft) {
        _state.value = _state.value.copy(draft = draft, hasMoreQuestions = DiaryPage.hasMore(draft, bank, answered))
    }

    /**
     * Записать черновик. «Записано» отмечаем только после записи: если её прервут на полпути
     * (база откатит незаконченную транзакцию), правки останутся «несохранёнными» и запишутся потом.
     */
    private suspend fun save() {
        if (!dirty) return
        val draft = _state.value.draft
        diary.save(draft.toEntry())
        // Пока писали, могли набрать ещё — тогда черновик уже другой, и он запишется следующим
        if (_state.value.draft == draft) dirty = false
    }

    private companion object {
        /** Пауза в наборе, после которой текст пишется в базу. */
        const val TYPING_PAUSE_MS = 600L
    }
}
