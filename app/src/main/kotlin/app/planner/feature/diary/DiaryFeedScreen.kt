package app.planner.feature.diary

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.R
import app.planner.common.DateTexts
import app.planner.common.PlannerDatePickerDialog
import app.planner.core.designsystem.component.SectionLabel
import app.planner.core.designsystem.theme.PlannerTheme
import app.planner.core.domain.model.DiaryEntry
import app.planner.core.domain.model.Emotion
import java.time.LocalDate
import java.time.YearMonth

/**
 * Лента дневника — все записи, от новых к старым, по месяцам. Открывается значком
 * «Все записи» на сегодняшней странице. Нажали на день — открылась его страница, там можно дописать.
 *
 * Сверху — поиск, график настроения и сил за месяц (DiaryChartView), тихая строка «Год назад»
 * (если в тот день писали) и «Записать за другой день». При поиске всё это прячется.
 * Дни без записей в ленте не показываем: лента не должна выглядеть «дырявой» и упрекать пропусками.
 *
 * @param onOpenDay открыть страницу дня (записанного или выбранного в календаре).
 */
@Composable
fun DiaryFeedScreen(
    onBack: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    contentPadding: PaddingValues,
    viewModel: DiaryFeedViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DiaryFeedContent(state, contentPadding, onBack, onOpenDay)
}

/**
 * Рисующая часть ленты — без ViewModel, её можно показать в превью.
 *
 * Поиск — здесь, а не во ViewModel: искать нужно и по текстам вопросов, и по словам настроения
 * и эмоций, а они на языке приложения (ресурсы). remember(...) пересчитывает найденное,
 * только когда поменялись записи, запрос или язык, а не при каждой перерисовке.
 *
 * Поле поиска — над списком, а не внутри LazyColumn: поле внутри списка, уехав за край
 * при прокрутке, теряет фокус, и клавиатура закрывается.
 */
@Composable
fun DiaryFeedContent(
    state: DiaryFeedUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var pickingDay by rememberSaveable { mutableStateOf(false) }
    // LocalResources, а не LocalContext.current.resources: сменится язык — найденное пересчитается
    val resources = LocalResources.current
    val found = remember(state.entries, query, resources) {
        DiaryFeed.search(state.entries, query) { searchText(it, resources) }
    }
    val months = remember(found) { DiaryFeed.byMonth(found) }
    val searching = query.isNotBlank()

    // График: какой месяц показан. Храним «сколько месяцев назад от текущего» — простое число,
    // его rememberSaveable переживёт и поворот экрана. 0 — текущий месяц
    var monthsBack by rememberSaveable { mutableIntStateOf(0) }
    val thisMonth = YearMonth.from(state.today)
    // Самый ранний месяц с отметками; null — отметок нет совсем, и графика нет
    val firstMonth = remember(state.entries) { DiaryChart.firstMonth(state.entries) }
    val chartMonth = thisMonth.minusMonths(monthsBack.toLong())
    val chartDays = remember(state.entries, chartMonth) { DiaryChart.month(state.entries, chartMonth) }

    Column(
        Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .consumeWindowInsets(contentPadding)
            .imePadding(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.cd_back))
            }
            Text(stringResource(R.string.diary_feed_title), style = MaterialTheme.typography.titleLarge)
        }
        // Искать есть в чём — тогда и поле поиска
        if (state.entries.isNotEmpty()) {
            SearchField(query, onQuery = { query = it })
        }
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            // Пока записи не прочитаны — список пустой. Иначе первой строкой встала бы кнопка «Записать
            // за другой день», а пришедший потом «Год назад» вставился бы над ней — и список, который
            // держится за верхнюю строку, оставил бы его за краем экрана
            if (!state.loaded) return@LazyColumn
            if (!searching) {
                firstMonth?.let { first ->
                    item(key = "chart") {
                        DiaryChartView(
                            days = chartDays,
                            month = chartMonth,
                            today = state.today,
                            first = first,
                            last = thisMonth,
                            // Месяц → «сколько месяцев назад»: разница в годах × 12 плюс разница в месяцах
                            onMonth = { m -> monthsBack = (thisMonth.year - m.year) * 12 + thisMonth.monthValue - m.monthValue },
                            onOpenDay = onOpenDay,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                }
                state.yearAgo?.let { entry ->
                    item(key = "year_ago") { YearAgoRow(entry.date, state.today, onClick = { onOpenDay(entry.date) }) }
                }
                item(key = "other_day") {
                    TextButton(onClick = { pickingDay = true }) {
                        Icon(Icons.Outlined.EditCalendar, null, Modifier.padding(end = 8.dp))
                        Text(stringResource(R.string.diary_other_day))
                    }
                }
            }
            if (found.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(if (searching) R.string.diary_search_empty else R.string.diary_feed_empty),
                        color = PlannerTheme.paper.inkMuted,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            months.forEach { (month, entries) ->
                item(key = "month_$month") {
                    SectionLabel(DateTexts.month(month, state.today), Modifier.padding(top = 12.dp))
                }
                items(entries, key = { it.date.toEpochDay() }) { entry ->
                    FeedCard(entry, query, state.today, onClick = { onOpenDay(entry.date) })
                }
            }
        }
    }

    if (pickingDay) {
        PlannerDatePickerDialog(
            // Чаще всего дописывают вчерашний день — с него календарь и открывается
            initial = state.today.minusDays(1),
            latest = state.today,
            onPick = { date ->
                pickingDay = false
                onOpenDay(date)
            },
            onDismiss = { pickingDay = false },
        )
    }
}

/** Поле поиска по записям; крестик справа очищает запрос. */
@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.cd_clear_search))
                }
            }
        },
        placeholder = { Text(stringResource(R.string.diary_search_hint)) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
    )
}

/**
 * «Год назад · 4 декабря 2025 ›» — тихая строка без цвета и без текста записи: воспоминание
 * бывает и о тяжёлом дне, поэтому открыть его или нет — решает человек.
 */
@Composable
private fun YearAgoRow(date: LocalDate, today: LocalDate, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        Text(
            stringResource(R.string.diary_year_ago, DateTexts.dayMonthYear(date, today)),
            color = PlannerTheme.paper.inkMuted,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = PlannerTheme.paper.inkMuted)
    }
}

/**
 * Карточка дня в ленте. Слева — полоска цвета настроения (того же, что у кружка на странице дня);
 * настроение не отмечали — полоски нет. Справа: дата, «хорошо · силы: обычно», слова-эмоции
 * и первые строки текста. При поиске текст начинается недалеко от найденного, найденное подсвечено.
 *
 * height(IntrinsicSize.Min) — «высота строки = высоте её содержимого»: без этого полоска
 * с fillMaxHeight не знала бы, до какой высоты тянуться.
 * clickable у всей строки собирает её для TalkBack в один элемент: дата, отметки и текст подряд.
 */
@Composable
private fun FeedCard(entry: DiaryEntry, query: String, today: LocalDate, onClick: () -> Unit) {
    val paper = PlannerTheme.paper
    val mood = entry.mood
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Box(
            Modifier
                .width(5.dp)
                .fillMaxHeight()
                .background(if (mood != null) moodColor(mood) else Color.Transparent, RoundedCornerShape(3.dp)),
        )
        Column(Modifier.padding(start = 12.dp)) {
            // «Пт, 4 декабря»; запись прошлых лет — с годом
            Text(
                DateTexts.weekdayShort(entry.date.dayOfWeek) + ", " + DateTexts.dayMonthYear(entry.date, today),
                style = MaterialTheme.typography.titleSmall,
            )
            val marks = listOfNotNull(
                mood?.let { stringResource(it.labelRes()) },
                entry.energy?.let { stringResource(R.string.diary_feed_energy, stringResource(it.labelRes())) },
            )
            if (marks.isNotEmpty()) {
                Text(marks.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = paper.inkMuted)
            }
            if (entry.emotions.isNotEmpty()) {
                // В порядке набора (Emotion.entries), а не в порядке нажатий: так карточки выглядят одинаково
                val words = Emotion.entries.filter { it in entry.emotions }.map { stringResource(it.labelRes()) }
                Text(words.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = paper.inkMuted)
            }
            val text = DiaryFeed.text(entry)
            if (text.isNotEmpty()) {
                val snippet = remember(text, query) { DiaryFeed.snippet(text, query) }
                val highlight = SpanStyle(background = MaterialTheme.colorScheme.primaryContainer)
                Text(
                    buildAnnotatedString {
                        append(snippet.text)
                        snippet.matches.forEach { addStyle(highlight, it.first, it.last + 1) }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/**
 * Весь текст записи, по которому ищем, на языке приложения: ответы и вопросы над ними,
 * слова настроения, сил и эмоций. Так «радость» найдёт дни, где отмечено это слово,
 * а слово из вопроса — ответы на этот вопрос.
 */
private fun searchText(entry: DiaryEntry, resources: Resources): String = buildList {
    entry.answers.forEach { answer ->
        answer.questionKey?.let(DiaryBank::textOf)?.let { add(resources.getString(it)) }
        add(answer.text)
    }
    entry.mood?.let { add(resources.getString(it.labelRes())) }
    entry.energy?.let { add(resources.getString(it.labelRes())) }
    entry.emotions.forEach { add(resources.getString(it.labelRes())) }
}.joinToString("\n")
