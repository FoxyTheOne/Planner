package app.planner.feature.diary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.planner.R
import app.planner.common.DateTexts
import app.planner.core.designsystem.theme.PlannerTheme
import app.planner.core.domain.model.Energy
import app.planner.core.domain.model.Mood
import java.time.LocalDate
import java.time.YearMonth

/**
 * График настроения и сил за месяц — вверху ленты дневника (решили 2026-12-11).
 *
 * Сверху «‹ Ноябрь ›» — листать месяцы. Ниже:
 * - настроение — точка дня на своей высоте («отлично» выше, «тяжело» ниже) и своего цвета,
 *   как кружок на странице дня. Соседние отмеченные дни соединены тонкой линией; день без отметки
 *   линию разрывает (DiaryChart.runs) — пропуск не выдаёт себя за «плохой день»;
 * - силы — маленький столбик под каждым днём: низкий, средний, высокий;
 * - числа месяца внизу: 1, 8, 15, 22, 29.
 * Нажали на день с отметкой — открылась его запись.
 *
 * Рисуем сами на Canvas («холсте»): библиотека графиков ради одного графика — лишний груз.
 * Canvas даёт размер области (size) и команды «нарисуй круг / линию / текст» в пикселях.
 *
 * TalkBack график пропускает (точки вслух — это шум) и читает сводку: «Ноябрь, настроение:
 * хорошо — 8 дней, ровно — 5 дней». Стрелки месяцев — обычные кнопки.
 *
 * @param month какой месяц показан; [first] и [last] — дальше них листать некуда.
 */
@Composable
fun DiaryChartView(
    days: List<ChartDay>,
    month: YearMonth,
    today: LocalDate,
    first: YearMonth,
    last: YearMonth,
    onMonth: (YearMonth) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val paper = PlannerTheme.paper
    val monthName = DateTexts.month(month, today)
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMonth(month.minusMonths(1)) }, enabled = month > first) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, stringResource(R.string.cd_prev_month))
            }
            Text(
                monthName,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onMonth(month.plusMonths(1)) }, enabled = month < last) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, stringResource(R.string.cd_next_month))
            }
        }

        if (days.none { it.marked }) {
            // Та же высота, что у графика: листаешь месяцы — лента под ним не прыгает
            Box(Modifier.fillMaxWidth().height(CHART_HEIGHT), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.diary_chart_empty), color = paper.inkMuted)
            }
            return@Column
        }

        val counts = DiaryChart.moodCounts(days).map { (mood, count) ->
            pluralStringResource(R.plurals.diary_chart_days, count, stringResource(mood.labelRes()), count)
        }
        val summary = if (counts.isEmpty()) {
            stringResource(R.string.diary_chart_empty)
        } else {
            stringResource(R.string.diary_chart_summary, monthName, counts.joinToString(", "))
        }
        MonthChart(
            days = days,
            onOpenDay = onOpenDay,
            modifier = Modifier
                .fillMaxWidth()
                .height(CHART_HEIGHT)
                .clearAndSetSemantics { contentDescription = summary },
        )
        // Подпись к столбикам внизу: точки понятны и так (цвета как у кружков), а столбики — нет.
        // TalkBack её пропускает: про силы он ничего не читает, подпись без графика — пустое слово
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = 4.dp)
                .clearAndSetSemantics {},
        ) {
            Box(
                Modifier
                    .size(width = 5.dp, height = 12.dp)
                    .background(paper.inkFaint, RoundedCornerShape(2.dp)),
            )
            Text(
                stringResource(R.string.diary_energy),
                style = MaterialTheme.typography.labelSmall,
                color = paper.inkMuted,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

/**
 * Сам рисунок. Ширина делится поровну на дни месяца: у дня свой «столбец» шириной [step],
 * его середина — x(день). По высоте сверху вниз: полоса настроения, полоса сил, строка чисел.
 */
@Composable
private fun MonthChart(days: List<ChartDay>, onOpenDay: (LocalDate) -> Unit, modifier: Modifier) {
    val paper = PlannerTheme.paper
    val outline = MaterialTheme.colorScheme.outline
    val background = MaterialTheme.colorScheme.background
    // moodColor — @Composable (берёт цвет из темы), а внутри Canvas темы нет: готовим цвета заранее
    val colors = Mood.entries.associateWith { moodColor(it) }
    val measurer = rememberTextMeasurer()
    val numberStyle = MaterialTheme.typography.labelSmall.copy(color = paper.inkMuted)
    val runs = remember(days) { DiaryChart.runs(days) }

    Canvas(
        modifier.pointerInput(days) {
            // Нажатие: в столбец какого дня попали — его запись и открываем (если там есть отметки)
            detectTapGestures { tap ->
                val index = (tap.x / (size.width.toFloat() / days.size)).toInt().coerceIn(days.indices)
                days[index].takeIf { it.marked }?.let { onOpenDay(it.date) }
            }
        },
    ) {
        val step = size.width / days.size
        fun x(index: Int) = step * (index + 0.5f)

        // Строка чисел внизу — её высота по размеру шрифта (с крупным шрифтом она выше)
        val numberHeight = measurer.measure("30", numberStyle).size.height.toFloat()
        val energyHeight = ENERGY_HEIGHT.toPx()
        val gap = 8.dp.toPx()
        val moodBottom = size.height - numberHeight - energyHeight - gap * 2
        val radius = minOf(step * 0.4f, 5.dp.toPx())

        // Высота точки: уровень 1 («тяжело») — внизу полосы, 5 («отлично») — вверху
        fun y(mood: Mood) = radius + (moodBottom - radius * 2) * (Mood.entries.size - mood.level) / (Mood.entries.size - 1)

        // Бледные направляющие на каждом уровне — чтобы было видно, где «ровно», а где «хорошо»
        Mood.entries.forEach { mood ->
            drawLine(outline.copy(alpha = 0.25f), Offset(0f, y(mood)), Offset(size.width, y(mood)), strokeWidth = 1f)
        }

        // Линии между соседними отмеченными днями
        runs.filter { it.size > 1 }.forEach { run ->
            val path = Path()
            run.forEachIndexed { i, day ->
                // Индекс дня в месяце — его число минус один (days идут с 1-го числа по порядку)
                val point = Offset(x(day.date.dayOfMonth - 1), y(day.mood!!))
                if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            drawPath(path, outline, style = Stroke(width = 1.5.dp.toPx()))
        }

        days.forEachIndexed { index, day ->
            // Точка настроения: цвет как у кружка, тонкая рамка — бледное «тяжело» не теряется на бумаге
            day.mood?.let { mood ->
                val center = Offset(x(index), y(mood))
                // Цвета настроения полупрозрачные (как у кружков) — сперва закрашиваем место цветом фона,
                // иначе сквозь точку просвечивала бы линия
                drawCircle(background, radius, center)
                drawCircle(colors.getValue(mood), radius, center)
                drawCircle(outline, radius, center, style = Stroke(width = 1.dp.toPx()))
            }
            // Столбик сил: треть, две трети или вся высота полосы
            day.energy?.let { energy -> drawEnergy(energy, x(index), step, moodBottom + gap, energyHeight, paper.inkFaint) }
        }

        // Числа: 1, 8, 15, 22, 29 — по неделям, не каждое (на 30 дней не хватит места)
        days.forEachIndexed { index, day ->
            if (day.date.dayOfMonth % 7 == 1) {
                val label = measurer.measure(day.date.dayOfMonth.toString(), numberStyle)
                drawText(label, topLeft = Offset(x(index) - label.size.width / 2f, size.height - numberHeight))
            }
        }
    }
}

/** Столбик сил дня с серединой [centerX]; полоса сил начинается на высоте [top]. */
private fun DrawScope.drawEnergy(
    energy: Energy,
    centerX: Float,
    step: Float,
    top: Float,
    height: Float,
    color: Color,
) {
    val barHeight = height * (energy.ordinal + 1) / Energy.entries.size
    val width = step * 0.5f
    drawRoundRect(
        color = color,
        topLeft = Offset(centerX - width / 2, top + height - barHeight),
        size = Size(width, barHeight),
        cornerRadius = CornerRadius(width / 3),
    )
}

/** Высота всего графика: полоса настроения, полоса сил и строка чисел. */
private val CHART_HEIGHT = 150.dp

/** Высота полосы сил под графиком настроения. */
private val ENERGY_HEIGHT = 18.dp
