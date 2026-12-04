package app.planner.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

/*
 * Подписи в узких столбиках (слова под кружками настроения, нижняя панель). С крупным шрифтом
 * в настройках телефона или на узком экране слово может не влезть и разорваться посередине
 * («Тыдзен / ь»). Правило доступности: человек увеличил шрифт — текст должен остаться крупным,
 * поэтому сначала стараемся перестроить экран (fitsOnOneLine), а уменьшаем только там,
 * где перестроить некуда (fittingStyle), и не мельче обычного размера.
 */

/**
 * Помещается ли каждое из [words] в ширину [width] одной строкой стилем [style] — полным размером,
 * который выбран в настройках телефона. Нет — экран показывает подписи по-другому
 * (как кружки настроения: одно слово под всем рядом вместо пяти под кружками).
 */
@Composable
fun fitsOnOneLine(words: List<String>, width: Dp, style: TextStyle): Boolean =
    fitRatio(words, width, style) >= 1f

/**
 * Стиль для ряда подписей, которые нельзя перестроить (нижняя панель): одним размером на всех,
 * не больше [base] и **не мельче обычного** — такого, как при шрифте 100% в настройках.
 *
 * Влезают — [base] без изменений. Нет — все подписи уменьшаются одинаково (одна крупная,
 * другая мелкая смотрелись бы неровно), но только до обычного размера: дальше уменьшать нельзя,
 * человек увеличил шрифт не просто так. Если не влезает даже обычный размер (очень узкий экран),
 * слово обрежется многоточием — на этот случай у подписи должен быть overflow = Ellipsis.
 */
@Composable
fun fittingStyle(words: List<String>, width: Dp, base: TextStyle): TextStyle {
    val density = LocalDensity.current
    val fontPx = with(density) { base.fontSize.toPx() }
    // Обычный размер: sp при шрифте 100% равен dp. Свой размер шрифта человек мог и уменьшить
    // (85%) — тогда «обычный» крупнее выбранного, и уменьшения не будет вовсе
    val normalPx = with(density) { base.fontSize.value.dp.toPx() }
    val ratio = fitRatio(words, width, base).coerceAtLeast(normalPx / fontPx)
    if (ratio >= 1f) return base
    // Вместе со шрифтом уменьшаем и расстояние между буквами и строками — иначе буквы
    // разъехались бы, а между строками зиял бы просвет
    return base.copy(
        fontSize = base.fontSize.scaled(ratio, density),
        letterSpacing = base.letterSpacing.scaled(ratio, density),
        lineHeight = base.lineHeight.scaled(ratio, density),
    )
}

/**
 * Во сколько раз можно (больше 1) или нужно (меньше 1) изменить шрифт, чтобы самое длинное
 * из [words] заняло ровно [width]. Ширина текста растёт вместе с размером шрифта,
 * поэтому хватает одной пропорции на всё.
 *
 * rememberTextMeasurer — «линейка» для текста: сколько места займёт строка этим шрифтом.
 */
@Composable
private fun fitRatio(words: List<String>, width: Dp, style: TextStyle): Float {
    val measurer = rememberTextMeasurer()
    val widthPx = with(LocalDensity.current) { width.toPx() }
    val widest = words.maxOfOrNull { measurer.measure(it, style).size.width } ?: return 1f
    if (widest == 0) return 1f
    // 0.97 — небольшой запас на округление при отрисовке
    return widthPx / widest * 0.97f
}

/**
 * Размер в sp, уменьшенный в [ratio] раз по-настоящему, на экране.
 *
 * Считаем через пиксели: с Android 14 крупный шрифт растёт нелинейно (мелкие подписи
 * увеличиваются сильнее крупных), поэтому «12sp × 0,8» на экране не равно «0,8 × 12sp».
 * toPx и toSp знают эту кривую и пересчитывают точно.
 * Размер в em (доля от шрифта) уменьшится сам вместе со шрифтом, «не задан» так и остаётся.
 */
private fun TextUnit.scaled(ratio: Float, density: Density): TextUnit =
    if (isSp) with(density) { (toPx() * ratio).toSp() } else this
