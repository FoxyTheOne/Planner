package app.planner.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.planner.R
import app.planner.core.designsystem.theme.PlannerTheme
import app.planner.core.domain.recurrence.HabitDay
import app.planner.core.domain.recurrence.HabitHistory
import app.planner.core.domain.recurrence.RecentDay
import java.time.LocalDate

/**
 * Мягкая статистика привычки: строка «За 30 дней — 18 раз» и полоска квадратиков, день за днём.
 *
 * Квадратик дня:
 * - закрашен — привычку отметили;
 * - только рамка — в этот день она выпадала, но отметки нет;
 * - пусто — в этот день её не было (пауза или не её день недели). Пауза видна «дыркой» в полоске.
 *
 * Чего здесь нарочно нет: «из 26», процентов и серий — почему, см. [HabitHistory].
 *
 * Полоску TalkBack пропускает (`clearAndSetSemantics {}`): 30 квадратиков подряд вслух —
 * это шум. Главное он прочитает в строке над ней.
 */
@Composable
fun HabitHistoryView(history: HabitHistory, modifier: Modifier = Modifier) {
    val paper = PlannerTheme.paper
    val accent = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    Column(modifier) {
        Text(
            habitHistoryText(history),
            color = paper.inkMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clearAndSetSemantics {},
        ) {
            val shape = RoundedCornerShape(2.dp)
            // Всегда 30 мест, даже если привычке три дня: квадратики одного размера, новые — справа.
            // Дни до начала привычки — пустые места слева
            repeat(HabitHistory.DAYS - history.days.size) { Box(Modifier.weight(1f)) }
            history.days.forEach { day ->
                Box(
                    Modifier
                        .weight(1f)
                        .aspectRatio(1f) // высота = ширине: квадрат
                        .then(
                            when (day) {
                                in history.done -> Modifier.background(accent, shape)
                                in history.planned -> Modifier.border(1.dp, outline, shape)
                                else -> Modifier
                            },
                        ),
                )
            }
        }
    }
}

/**
 * «За 30 дней — 18 раз», «С 10 октября — 2 раза» или «Отметок пока нет».
 * Общая: её показывают и редактор привычки, и раздел «Привычки» на экране цели.
 */
@Composable
fun habitHistoryText(history: HabitHistory): String {
    val count = history.doneCount
    return when {
        count == 0 -> stringResource(R.string.habit_stats_none)
        // У plurals два «числа»: первое выбирает форму слова (раз / раза), остальные — то, что подставить в текст
        history.startedRecently ->
            pluralStringResource(
                R.plurals.habit_stats_since,
                count,
                DateTexts.dayMonth(history.from),
                count
            )

        else -> pluralStringResource(R.plurals.habit_stats_month, count, count)
    }
}

/**
 * Последние дни привычки кружками, под ними — дни недели: «○ ● ● ○ ● · ●» / «Пт Сб Вс Пн Вт Ср Чт».
 * Нажала на кружок — привычка отмечена за тот день (или отметка снята). Так можно отметить
 * вчерашнее чтение, если читала уже после полуночи, или то, что забыла отметить вечером.
 *
 * Кружок дня:
 * - закрашен — отмечено;
 * - только рамка — в этот день привычка была, можно отметить;
 * - маленькая точка — в этот день её не было (ещё не началась, пауза, не её день недели), нажать нельзя.
 * Сегодняшний день подписан ярче — чтобы сразу найти, где «сейчас».
 *
 * Для TalkBack каждый кружок — флажок («Вт, 24 ноября, отмечено»), его можно переключить.
 * Дни без привычки он пропускает: в них нечего делать.
 */
@Composable
fun HabitRecentDays(
    days: List<RecentDay>,
    today: LocalDate,
    onToggle: (HabitDay) -> Unit,
    modifier: Modifier = Modifier,
) {
    val paper = PlannerTheme.paper
    val accent = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    Row(modifier.fillMaxWidth()) {
        days.forEach { day ->
            val habit = day.habit
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    // toggleable — «переключатель»: сам знает, отмечен ли он, и сообщает TalkBack роль «флажок».
                    // У дня без привычки его нет: такой кружок не нажимается и TalkBack его пропускает
                    .then(
                        if (habit != null) {
                            Modifier
                                .toggleable(
                                    value = day.isDone,
                                    role = Role.Checkbox,
                                    onValueChange = { onToggle(habit) },
                                )
                                .semantics { contentDescription = DateTexts.weekdayDayMonth(day.date) }
                        } else {
                            Modifier.clearAndSetSemantics {}
                        },
                    )
                    .padding(vertical = 4.dp),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(28.dp)) {
                    when {
                        day.isDone -> Box(Modifier.fillMaxSize().background(accent, CircleShape))
                        habit != null -> Box(Modifier.fillMaxSize().border(1.5.dp, outline, CircleShape))
                        else -> Box(Modifier.size(4.dp).background(outline, CircleShape))
                    }
                }
                Text(
                    DateTexts.weekdayShort(day.date.dayOfWeek),
                    color = if (day.date == today) paper.ink else paper.inkMuted,
                    fontWeight = if (day.date == today) FontWeight.Medium else null,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
