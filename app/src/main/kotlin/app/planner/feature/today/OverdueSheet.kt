package app.planner.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.planner.R
import app.planner.common.DateTexts
import app.planner.core.designsystem.component.DashedRule
import app.planner.core.designsystem.component.PaperChip
import app.planner.core.designsystem.component.SectionLabel
import app.planner.core.designsystem.theme.PlannerTheme
import app.planner.core.domain.model.Slot
import app.planner.core.domain.model.Task
import app.planner.core.domain.overdue.OverdueGroup
import java.time.LocalDate

/**
 * Разбор хвостов: по одной задаче или всё сразу. У задачи — «Сегодня», «Завтра», «В список» и «Готово»
 * (сделала — отметить сразу, без переноса вручную). Разобрали всё — шторка закрывается сама (TodayScreen).
 * «Не сейчас» прячет баннер до завтра —
 * без упрёков, задачи никуда не денутся.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverdueSheet(
    overdue: Map<OverdueGroup, List<Task>>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSchedule: (Task, Slot) -> Unit,
    onReturnToList: (Task) -> Unit,
    onDone: (Task) -> Unit,
    onAllToToday: () -> Unit,
    onAllBack: () -> Unit,
    onNotNow: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        OverdueSheetBody(
            overdue = overdue,
            today = today,
            onSchedule = onSchedule,
            onReturnToList = onReturnToList,
            onDone = onDone,
            onAllToToday = onAllToToday,
            onAllBack = onAllBack,
            onNotNow = onNotNow,
        )
    }
}

/**
 * Содержимое шторки без выезжающей рамки ModalBottomSheet.
 * Вынесено отдельно, чтобы его можно было показать в превью Android Studio:
 * сама шторка — всплывающее окно, а такие окна обычное превью не рисует.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverdueSheetBody(
    overdue: Map<OverdueGroup, List<Task>>,
    today: LocalDate,
    onSchedule: (Task, Slot) -> Unit,
    onReturnToList: (Task) -> Unit,
    onDone: (Task) -> Unit,
    onAllToToday: () -> Unit,
    onAllBack: () -> Unit,
    onNotNow: () -> Unit,
) {
    Column(
        Modifier
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp)
    ) {
        Text(stringResource(R.string.overdue_title), style = MaterialTheme.typography.titleLarge)

        LazyColumn(Modifier.heightIn(max = 440.dp)) {
            OverdueGroup.entries.forEach { group ->
                val groupTasks = overdue[group].orEmpty()
                if (groupTasks.isNotEmpty()) {
                    item(key = "g_$group") { SectionLabel(stringResource(group.labelRes())) }
                    items(groupTasks, key = { it.id }) { task ->
                        OverdueItem(
                            task = task,
                            onToday = { onSchedule(task, Slot(today, task.partOfDay)) },
                            onTomorrow = {
                                onSchedule(
                                    task,
                                    Slot(today.plusDays(1), task.partOfDay)
                                )
                            },
                            onBack = { onReturnToList(task) },
                            onDone = { onDone(task) },
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
        ) {
            OutlinedButton(onClick = onAllToToday, modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.overdue_all_today),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(onClick = onAllBack, modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.overdue_all_back),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        TextButton(onClick = onNotNow, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.action_not_now))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverdueItem(
    task: Task,
    onToday: () -> Unit,
    onTomorrow: () -> Unit,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                task.title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Text(
                DateTexts.shortDay(task.date!!),
                color = PlannerTheme.paper.inkMuted,
                style = MaterialTheme.typography.labelMedium
            )
        }
        // FlowRow — ряд, который сам переносит кнопки на вторую строку, если в одну не влезают
        // (четыре кнопки на узком телефоне или крупном шрифте)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
        ) {
            PaperChip(stringResource(R.string.day_today), selected = false, onClick = onToday)
            PaperChip(stringResource(R.string.day_tomorrow), selected = false, onClick = onTomorrow)
            // Шаг цели возвращается не в список, а в свою цель — так и пишем, чтобы его не искали в списках
            PaperChip(
                stringResource(if (task.isGoalStep) R.string.action_to_goal else R.string.action_to_list),
                selected = false,
                onClick = onBack,
            )
            // Уже сделала — отметить прямо отсюда (перенесётся на сегодня как сделанное)
            PaperChip(stringResource(R.string.action_done), selected = false, onClick = onDone)
        }
        DashedRule()
    }
}

private fun OverdueGroup.labelRes(): Int = when (this) {
    OverdueGroup.YESTERDAY -> R.string.overdue_yesterday
    OverdueGroup.THIS_WEEK -> R.string.overdue_this_week
    OverdueGroup.OLDER -> R.string.overdue_older
}
