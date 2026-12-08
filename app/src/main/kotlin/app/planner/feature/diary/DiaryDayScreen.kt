package app.planner.feature.diary

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.R
import app.planner.common.DateTexts
import app.planner.common.fitsOnOneLine
import app.planner.core.designsystem.component.DashedRule
import app.planner.core.designsystem.component.PaperChip
import app.planner.core.designsystem.component.SectionLabel
import app.planner.core.designsystem.theme.PlannerTheme
import app.planner.core.domain.model.Emotion
import app.planner.core.domain.model.Energy
import app.planner.core.domain.model.Mood
import java.time.LocalDate

/**
 * Вкладка «Дневник» — страница одного дня. Сверху то, что отмечается одним касанием
 * (настроение, силы), ниже — вопрос дня и заметки, в самом низу — слова-эмоции.
 * Всё необязательно и сохраняется само (см. DiaryDayViewModel).
 *
 * LifecycleResumeEffect — «пока экран на виду»: блок выполняется, когда экран показался
 * (открыли вкладку, вернулись в приложение), а onPauseOrDispose — когда скрылся.
 * Показался — проверяем, не сменился ли день; скрылся — дописываем набранное в базу.
 *
 * Тот же экран открывается из ленты на прошлый день (какой — DiaryDayViewModel берёт из адреса).
 *
 * @param onOpenFeed открыть ленту — значок в углу сегодняшней страницы; null — значка нет.
 * @param onBack стрелка «Назад» — у страницы прошлого дня; null — стрелки нет (это вкладка).
 */
@Composable
fun DiaryDayScreen(
    contentPadding: PaddingValues,
    onOpenFeed: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    viewModel: DiaryDayViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { viewModel.saveNow() }
    }
    DiaryDayContent(
        state = state,
        contentPadding = contentPadding,
        onOpenFeed = onOpenFeed,
        onBack = onBack,
        onShowDay = viewModel::showDay,
        onMood = viewModel::setMood,
        onEnergy = viewModel::setEnergy,
        onEmotion = viewModel::toggleEmotion,
        onAnswer = viewModel::setAnswer,
        onRefreshQuestion = viewModel::refreshQuestion,
        onAddQuestion = viewModel::addQuestion,
        onNotes = viewModel::setNotes,
    )
}

/**
 * Рисующая часть страницы: только разметка, без ViewModel — её можно показать в превью.
 *
 * Обычный Column с прокруткой, а не LazyColumn: страница короткая, а поля ввода в LazyColumn
 * теряют фокус и клавиатуру, когда уезжают за край экрана.
 * imePadding — отступ снизу на высоту клавиатуры, чтобы поле, в котором пишут, не пряталось под ней.
 * consumeWindowInsets — «нижняя панель уже учтена в contentPadding»: без него отступ под клавиатуру
 * получился бы на высоту панели больше.
 */
@Composable
fun DiaryDayContent(
    state: DiaryDayUiState,
    contentPadding: PaddingValues,
    onOpenFeed: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onShowDay: (LocalDate) -> Unit,
    onMood: (Mood) -> Unit,
    onEnergy: (Energy) -> Unit,
    onEmotion: (Emotion) -> Unit,
    onAnswer: (index: Int, text: String) -> Unit,
    onRefreshQuestion: (index: Int) -> Unit,
    onAddQuestion: () -> Unit,
    onNotes: (String) -> Unit,
) {
    val draft = state.draft
    Column(
        Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
    ) {
        DiaryHeader(state, onOpenFeed, onBack, onShowDay)
        // Пока запись не прочитана — только заголовок, без пустых полей (см. DiaryDayUiState.loaded)
        if (!state.loaded) return@Column

        SectionLabel(stringResource(R.string.diary_how_was_day), Modifier.padding(top = 12.dp))
        MoodPicker(draft.mood, onMood)

        // «Силы» и три таблетки — в одном FlowRow: не влезают в строку (крупный шрифт) — таблетки
        // переносятся на следующую строку от левого края, а не громоздятся столбиком справа от подписи
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 16.dp),
        ) {
            Text(
                stringResource(R.string.diary_energy),
                color = PlannerTheme.paper.inkMuted,
                modifier = Modifier.padding(end = 4.dp),
            )
            Energy.entries.forEach { energy ->
                PaperChip(stringResource(energy.labelRes()), energy == draft.energy, onClick = { onEnergy(energy) })
            }
        }

        DashedRule(Modifier.padding(top = 20.dp, bottom = 8.dp))

        draft.questions.forEachIndexed { index, question ->
            QuestionField(
                question = question,
                // «↻» — только пока не ответили: написанное не меняем на другой вопрос
                canRefresh = state.hasMoreQuestions && question.answer.isBlank(),
                onAnswer = { onAnswer(index, it) },
                onRefresh = { onRefreshQuestion(index) },
            )
        }
        if (state.hasMoreQuestions) {
            TextButton(onClick = onAddQuestion) {
                Icon(Icons.Outlined.Add, null, Modifier.padding(end = 6.dp))
                Text(stringResource(R.string.diary_add_question))
            }
        }

        SectionLabel(stringResource(R.string.diary_notes), Modifier.padding(top = 8.dp))
        OutlinedTextField(
            value = draft.notes,
            onValueChange = onNotes,
            placeholder = { Text(stringResource(R.string.diary_notes_hint)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        )

        EmotionsSection(draft.emotions, onEmotion)
    }
}

/**
 * «Пятница», ниже «4 декабря» (запись прошлых лет — с годом). Ночью (до 5 утра) дневник открывает
 * вчерашний день — тогда у даты пометка «вчера» и кнопка перейти на сегодняшнюю запись (и обратно).
 *
 * Справа на сегодняшней странице — значок ленты «Все записи»; слева на странице прошлого дня — «Назад».
 * offset сдвигает кнопки к краям на поле вокруг значка: сам значок встаёт ровно по краю текста.
 */
@Composable
private fun DiaryHeader(
    state: DiaryDayUiState,
    onOpenFeed: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onShowDay: (LocalDate) -> Unit,
) {
    val date = state.draft.date
    val yesterday = state.today.minusDays(1)
    Row(Modifier.padding(top = 8.dp)) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.cd_back))
            }
        }
        DiaryDate(state, date, yesterday, onShowDay, Modifier.weight(1f))
        if (onOpenFeed != null) {
            IconButton(onClick = onOpenFeed, modifier = Modifier.offset(x = 12.dp)) {
                Icon(Icons.Outlined.AutoStories, stringResource(R.string.diary_feed_title))
            }
        }
    }
}

/** Дата страницы и ночные кнопки «Перейти на сегодня» / «Вернуться ко вчера» (см. [DiaryHeader]). */
@Composable
private fun DiaryDate(
    state: DiaryDayUiState,
    date: LocalDate,
    yesterday: LocalDate,
    onShowDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(DateTexts.weekday(date), style = MaterialTheme.typography.headlineMedium)
        val mark = if (date == yesterday) " · " + stringResource(R.string.diary_yesterday) else ""
        Text(
            DateTexts.dayMonthYear(date, state.today) + mark,
            style = MaterialTheme.typography.bodyMedium,
            color = PlannerTheme.paper.inkMuted,
        )
        if (state.night) {
            when (date) {
                yesterday -> TextButton(onClick = { onShowDay(state.today) }) {
                    Text(stringResource(R.string.diary_to_today))
                }

                state.today -> TextButton(onClick = { onShowDay(yesterday) }) {
                    Text(stringResource(R.string.diary_to_yesterday))
                }
            }
        }
    }
}

/**
 * Пять кружков настроения со словами под ними. Нажали выбранный ещё раз — отметка снимается.
 *
 * Каждый кружок со своим словом — один элемент для TalkBack (selectable собирает их вместе):
 * он прочитает «так себе, выбрано» как один переключатель из пяти (Role.RadioButton).
 * Выбранный кружок — с тёмной обводкой: одного оттенка мало, чтобы заметить выбор.
 *
 * Слова — всегда полного размера, какой выбран в настройках телефона: человек увеличил шрифт,
 * чтобы видеть, уменьшать его обратно нельзя. Кружки всегда в одну строку (каждому — пятая часть
 * ширины), а слова — как получится:
 * - влезают под кружками (fitsOnOneLine) — по слову под каждым;
 * - не влезают (крупный шрифт, узкий экран) — под кружками пусто, а под всем рядом одна строка:
 *   выбранное слово или, пока ничего не выбрано, концы шкалы «тяжело … отлично» (MoodScaleLine).
 *   Тогда название кружка для TalkBack задаём сами (contentDescription), ведь текста в нём нет.
 *
 * BoxWithConstraints — «коробка, которая знает свою ширину»: по ней считаем ширину одного столбика.
 */
@Composable
private fun MoodPicker(selected: Mood?, onMood: (Mood) -> Unit) {
    val paper = PlannerTheme.paper
    val words = Mood.entries.map { stringResource(it.labelRes()) }
    val style = MaterialTheme.typography.labelMedium
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        // Меряем по отдельным словам («так» и «себе»): подпись из двух слов может перенестись
        // по пробелу, а одно слово разрывать нельзя
        val wordsUnderCircles = fitsOnOneLine(
            words = words.flatMap { it.split(' ') },
            width = maxWidth / Mood.entries.size - MOOD_WORD_GAP * 2,
            style = style,
        )
        Column {
            Row(Modifier.fillMaxWidth()) {
                Mood.entries.forEachIndexed { index, mood ->
                    val isSelected = mood == selected
                    val word = words[index]
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onMood(mood) })
                            .then(if (wordsUnderCircles) Modifier else Modifier.semantics { contentDescription = word })
                            .padding(vertical = 6.dp),
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .background(moodColor(mood), CircleShape)
                                .border(
                                    width = if (isSelected) 2.5.dp else 0.5.dp,
                                    color = if (isSelected) paper.ink else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape,
                                ),
                        )
                        if (wordsUnderCircles) {
                            // Строк — сколько слов в подписи: «так себе» переносится по пробелу,
                            // а «тяжело» — никогда
                            Text(
                                word,
                                style = style,
                                color = if (isSelected) paper.ink else paper.inkMuted,
                                textAlign = TextAlign.Center,
                                maxLines = word.split(' ').size,
                                modifier = Modifier.padding(start = MOOD_WORD_GAP, top = 6.dp, end = MOOD_WORD_GAP),
                            )
                        }
                    }
                }
            }
            if (!wordsUnderCircles) {
                MoodScaleLine(selectedWord = selected?.let { words[it.ordinal] }, words = words, style = style)
            }
        }
    }
}

/**
 * Строка под кружками, когда слова под ними не влезают: выбранное слово по центру,
 * а пока ничего не выбрано — концы шкалы, «тяжело» слева и «отлично» справа.
 * Высота одна и та же (одна строка), поэтому при выборе ничего не прыгает.
 *
 * clearAndSetSemantics {} прячет строку от TalkBack: он и так прочитает название и выбор
 * у каждого кружка, повторять незачем.
 */
@Composable
private fun MoodScaleLine(selectedWord: String?, words: List<String>, style: TextStyle) {
    val paper = PlannerTheme.paper
    val modifier = Modifier.fillMaxWidth().padding(top = 2.dp).clearAndSetSemantics {}
    if (selectedWord != null) {
        Text(
            selectedWord,
            style = style,
            color = paper.ink,
            textAlign = TextAlign.Center,
            modifier = modifier,
        )
    } else {
        Row(modifier, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(words.first(), style = style, color = paper.inkMuted)
            Text(words.last(), style = style, color = paper.inkMuted, textAlign = TextAlign.End)
        }
    }
}

/** Отступ слова от краёв своего столбика — чтобы соседние слова не слипались. */
private val MOOD_WORD_GAP = 2.dp

/**
 * Вопрос и поле для ответа. Справа у вопроса — «↻» (другой вопрос), пока ничего не написано.
 * Ключ вопроса из более новой версии приложения (текста для него нет) — поле без вопроса над ним:
 * ответ всё равно виден и не теряется.
 */
@Composable
private fun QuestionField(
    question: PageQuestion,
    canRefresh: Boolean,
    onAnswer: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    Column(Modifier.padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                DiaryBank.textOf(question.key)?.let { stringResource(it) }.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (canRefresh) {
                IconButton(onClick = onRefresh) {
                    Icon(
                        Icons.Outlined.Refresh,
                        stringResource(R.string.diary_other_question),
                        tint = PlannerTheme.paper.inkMuted,
                    )
                }
            }
        }
        OutlinedTextField(
            value = question.answer,
            onValueChange = onAnswer,
            placeholder = { Text(stringResource(R.string.diary_answer_hint)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        )
    }
}

/**
 * «Что чувствовалось» — 16 слов. Свёрнуто, чтобы не загромождать страницу: видны только выбранные
 * слова (нажали — снято). Стрелка или сама строка раскрывает все слова.
 * Раскрыто или нет — помнит экран (rememberSaveable), а не запись: это не часть дня.
 *
 * Слова — в самом низу страницы, и раскрытые оказались бы за краем экрана. Поэтому при раскрытии
 * страница сама прокручивается к ним: BringIntoViewRequester — «попросить прокрутку показать
 * этот элемент». Просим через кадр (withFrameNanos): сперва слова должны появиться на странице.
 */
@Composable
private fun EmotionsSection(selected: Set<Emotion>, onEmotion: (Emotion) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val words = remember { BringIntoViewRequester() }
    LaunchedEffect(expanded) {
        if (expanded) {
            withFrameNanos { }
            words.bringIntoView()
        }
    }
    // Bottom: у подписи раздела сверху отступ, и по центру стрелка встала бы выше слов
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clickable { expanded = !expanded },
    ) {
        SectionLabel(stringResource(R.string.diary_emotions), Modifier.weight(1f))
        Icon(
            if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            stringResource(if (expanded) R.string.cd_diary_emotions_close else R.string.cd_diary_emotions_open),
            tint = PlannerTheme.paper.inkMuted,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp),
        )
    }
    // Порядок слов — как в наборе (сначала приятные, потом трудные), а не в порядке нажатий
    val shown = if (expanded) Emotion.entries else Emotion.entries.filter { it in selected }
    if (shown.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .padding(top = 8.dp)
                .bringIntoViewRequester(words),
        ) {
            shown.forEach { emotion ->
                PaperChip(stringResource(emotion.labelRes()), emotion in selected, onClick = { onEmotion(emotion) })
            }
        }
    }
}
