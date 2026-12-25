package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.theme.SiteColors
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.siteColors
import kotlin.math.max
import kotlin.math.roundToInt

/** One of the things a chart compares, with a figure for each of its places. */
@Immutable
internal data class Series(val name: String, val color: Color, val values: List<Long>)

/** The website's sizes. */
private val PlotHeight = 214.dp
private val AxisHeight = 30.dp
private val LegendHeight = 24.dp
internal val TimeChartHeight = PlotHeight + AxisHeight + LegendHeight
internal val NamesChartHeight = 34.dp * 10 + AxisHeight + LegendHeight
private val AxisRoom = 40.dp
private val NameRoom = 118.dp
private val EndRoom = 8.dp
private val TextGap = 8.dp
private val BarGap = 4.dp

/** How the figures and names of a chart are written. */
private class Ink(val measurer: TextMeasurer, val style: TextStyle, val lang: AppLanguage) {
    fun write(text: String, constraints: Constraints = Constraints()): TextLayoutResult =
        measurer.measure(text, style, TextOverflow.Ellipsis, maxLines = NAME_LINES, constraints = constraints)

    fun write(number: Long): TextLayoutResult = measurer.measure(Formatters.number(number, lang), style.merge(TabularFigures))
}

private const val NAME_LINES = 2

@Composable
private fun rememberInk(): Ink {
    val style = MaterialTheme.typography.labelSmall.copy(
        color = siteColors.mutedText, fontWeight = FontWeight.Normal, lineHeight = 12.sp, textAlign = TextAlign.End,
    )
    val measurer = rememberTextMeasurer(cacheSize = 0) // what is written is kept with the drawing
    val lang = currentLanguage()
    return remember(measurer, style, lang) { Ink(measurer, style, lang) }
}

/** The value axis of a chart: its highest line, and the numbers at its lines. */
private class Scale(val top: Long, val numbers: List<TextLayoutResult>)

@Composable
private fun rememberScale(series: List<Series>, ink: Ink): Scale = remember(series, ink) {
    val step = axisStep(series.maxOf { it.values.maxOrNull() ?: 0 })
    Scale(step * AXIS_STEPS, (0..AXIS_STEPS).map { ink.write(it * step) })
}

/** "14 Dec, Workers 0, Employers 2": what a screen reader says about a place of a chart. */
private fun reading(place: String, series: List<Series>, at: Int, lang: AppLanguage): String =
    (listOf(place) + series.map { "${it.name} ${Formatters.number(it.values[at], lang)}" }).joinToString(", ")

/** How many of something there were in each of the weeks: as areas, or as [bars] next to each other. */
@Composable
internal fun TimeChart(weeks: List<String>, series: List<Series>, bars: Boolean, modifier: Modifier = Modifier) {
    val touched = remember(weeks, series) { mutableStateOf<Int?>(null) }
    val time = remember(weeks, bars) { TimeAxis(weeks.size, bars) }
    val ink = rememberInk()
    val scale = rememberScale(series, ink)
    val names = remember(weeks, ink) { weeks.map { ink.write(it) } }
    val colors = siteColors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val room = with(LocalDensity.current) { maxOf(AxisRoom, scale.numbers.maxOf { it.size.width }.toDp() + TextGap) }
    val axis = with(LocalDensity.current) { maxOf(AxisHeight, names.maxOf { it.size.height }.toDp() + TextGap) }
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(PlotHeight + axis)
                .pointerInput(touched, time, room, rtl) {
                    detectTapGestures { p -> touched.toggle(time.at(partOfPlot(p.x, room, rtl))) }
                }
                .pointerInput(touched, time, room, rtl) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        touched.value = time.at(partOfPlot(change.position.x, room, rtl))
                    }
                }
                .drawWithCache {
                    val plot = Plot(room.toPx(), size.width - room.toPx() - EndRoom.toPx(), PlotHeight.toPx(), scale.top)
                    timeChart(if (bars) Bars(series, time, plot, this) else Areas(series, time, plot), plot, names, scale, touched, colors)
                },
        ) {
            Row(Modifier.fillMaxSize().padding(start = room, end = EndRoom, bottom = axis)) {
                weeks.forEachIndexed { i, week ->
                    Box(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = reading(week, series, i, ink.lang) })
                }
            }
            touched.value?.let { at ->
                Tooltip(weeks[at], series, at, ink.lang) { card, box ->
                    val x = room.toPx() + time.part(at) * (box.width - room.toPx() - EndRoom.toPx())
                    val away = TextGap.toPx() * 2
                    val start = if (x < box.width / 2) x + away else x - away - card.width
                    IntOffset(start.roundToInt(), TextGap.roundToPx())
                }
            }
        }
        Legend(series)
    }
}

/** Shows the figures of a place, or hides them again when it is touched once more. */
private fun MutableState<Int?>.toggle(at: Int) {
    value = at.takeIf { it != value }
}

/** How far between the beginning (0) and the end (1) of a chart over time something at [x] is. */
private fun PointerInputScope.partOfPlot(x: Float, room: Dp, rtl: Boolean): Float =
    ((if (rtl) size.width - x else x) - room.toPx()) / (size.width - room.toPx() - EndRoom.toPx())

/** The part of a chart over time between its axes. Positions count from the side where the page begins. */
private class Plot(val left: Float, val width: Float, val bottom: Float, val top: Long) {
    fun x(part: Float) = left + width * part
    fun y(value: Long) = bottom - bottom * value / top
}

/** How the figures of the weeks are shown. */
private interface Marks {
    val centers: List<Float>

    /** Which week is [touched], beneath the lines of the scale. */
    fun DrawScope.back(touched: Int, colors: SiteColors) = Unit

    fun DrawScope.front(touched: Int?, colors: SiteColors)
}

/** Two bars for each week. */
private class Bars(private val series: List<Series>, time: TimeAxis, private val plot: Plot, density: Density) : Marks {
    override val centers = List(time.count) { plot.x(time.part(it)) }
    private val band = plot.width / time.count
    private val shapes = with(density) {
        val gap = (if (band > WIDE_BAND.toPx()) BarGap else 2.dp).toPx()
        val thick = ((band * BAND_USED - gap) / 2).coerceAtMost(24.dp.toPx())
        series.mapIndexed { s, one ->
            val left = if (s == 0) -gap / 2 - thick else gap / 2
            Path().apply { one.values.forEachIndexed { i, value -> if (value > 0) addBar(centers[i] + left, thick, plot.y(value), plot.bottom, 2.dp.toPx()) } }
        }
    }

    override fun DrawScope.back(touched: Int, colors: SiteColors) =
        drawRect(colors.muted, Offset(centers[touched] - band / 2, 0f), Size(band, plot.bottom))

    override fun DrawScope.front(touched: Int?, colors: SiteColors) = series.forEachIndexed { s, one -> drawPath(shapes[s], one.color) }

    private companion object {
        val WIDE_BAND = 16.dp
        const val BAND_USED = 0.8f
    }
}

/** A line for each of the figures, and the area under it. */
private class Areas(private val series: List<Series>, time: TimeAxis, private val plot: Plot) : Marks {
    override val centers = List(time.count) { plot.x(time.part(it)) }
    private val lines = series.map { curve(centers, it.values.map(plot::y)) }
    private val filled = lines.map { it.closedAt(plot.bottom, centers) }

    override fun DrawScope.front(touched: Int?, colors: SiteColors) {
        series.forEachIndexed { s, one ->
            drawPath(filled[s], one.color, alpha = if (s == 0) FIRST else SECOND)
            drawPath(lines[s], one.color, style = Stroke(1.5.dp.toPx()))
        }
        touched?.let { drawLine(colors.mutedText, Offset(centers[it], 0f), Offset(centers[it], plot.bottom), 1.dp.toPx()) }
        // One week alone makes no line
        (touched ?: 0.takeIf { centers.size == 1 })?.let { at ->
            series.forEach { point(it.color, Offset(centers[at], plot.y(it.values[at])), colors.card) }
        }
    }

    private companion object {
        const val FIRST = 0.2f
        const val SECOND = 0.15f
    }
}

/** A chart over time: in Arabic it is drawn the other way round. */
@Suppress("LongParameterList")
private fun CacheDrawScope.timeChart(
    marks: Marks, plot: Plot, names: List<TextLayoutResult>, scale: Scale, touched: MutableState<Int?>, colors: SiteColors,
): DrawResult {
    val shown = roomFor(marks.centers, names.map { it.size.width.toFloat() }, size.width, TextGap.toPx() * 2)
    return onDrawBehind {
        val hair = 1.dp.toPx()
        mirrored {
            touched.value?.let { with(marks) { back(it, colors) } }
            for (line in 0..AXIS_STEPS) {
                val y = (plot.bottom * line / AXIS_STEPS).coerceAtLeast(hair / 2)
                drawLine(colors.border, Offset(plot.left, y), Offset(plot.left + plot.width, y), hair)
            }
            with(marks) { front(touched.value, colors) }
        }
        scale.numbers.forEachIndexed { i, number ->
            val y = plot.bottom - plot.bottom * i / AXIS_STEPS - number.size.height / 2
            write(number, plot.left - TextGap.toPx() - number.size.width / 2, y.coerceAtLeast(0f))
        }
        shown.forEach { (i, center) -> write(names[i], center, plot.bottom + 6.dp.toPx()) }
    }
}

/** A bar that stands on the ground, with its upper corners a little [round]. */
private fun Path.addBar(left: Float, thick: Float, top: Float, bottom: Float, round: Float) {
    val corner = CornerRadius(minOf(round, thick / 2, bottom - top))
    addRoundRect(RoundRect(left, top, left + thick, bottom, corner, corner, CornerRadius.Zero, CornerRadius.Zero))
}

/** A soft line through all points. */
@Suppress("MagicNumber") // a third of the way, as in every cubic curve
private fun curve(x: List<Float>, y: List<Float>): Path = Path().apply {
    val slopes = slopes(y)
    moveTo(x.first(), y.first())
    for (i in 1..y.lastIndex) {
        val part = (x[i] - x[i - 1]) / 3
        cubicTo(x[i - 1] + part, y[i - 1] + slopes[i - 1] / 3, x[i] - part, y[i] - slopes[i] / 3, x[i], y[i])
    }
}

/** The area between a line and the ground. */
private fun Path.closedAt(bottom: Float, x: List<Float>): Path = Path().also {
    it.addPath(this)
    it.lineTo(x.last(), bottom)
    it.lineTo(x.first(), bottom)
    it.close()
}

/** A point on a line, with a ring around it that keeps it apart from other lines. */
private fun DrawScope.point(color: Color, at: Offset, ring: Color) {
    drawCircle(ring, 6.dp.toPx(), at)
    drawCircle(color, 4.dp.toPx(), at)
}

private fun DrawScope.mirrored(draw: DrawScope.() -> Unit) {
    val rtl = layoutDirection == LayoutDirection.Rtl
    withTransform({ if (rtl) scale(-1f, 1f) }, draw)
}

/** Writes a text around [center], which counts from the side where the page begins. */
private fun DrawScope.write(text: TextLayoutResult, center: Float, top: Float) {
    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - center else center
    drawText(text, topLeft = Offset(x - text.size.width / 2, top))
}

/** Figures of things that have names, as bars below each other. */
@Composable
internal fun NamesChart(names: List<String>, series: List<Series>, modifier: Modifier = Modifier) {
    val touched = remember(names, series) { mutableStateOf<Int?>(null) }
    val ink = rememberInk()
    val scale = rememberScale(series, ink)
    val colors = siteColors
    val density = LocalDensity.current
    val texts = remember(names, ink, density) {
        with(density) { names.map { ink.write(it, Constraints(maxWidth = (NameRoom - TextGap * 2).roundToPx())) } }
    }
    val row = with(density) { (ink.style.lineHeight * NAME_LINES).toDp() + 10.dp }
    val axis = with(density) { maxOf(AxisHeight, scale.numbers.first().size.height.toDp() + TextGap) }
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(row * names.size + axis)
                .pointerInput(touched, row) {
                    detectTapGestures { p -> touched.toggle((p.y / row.toPx()).toInt().coerceIn(names.indices)) }
                }
                .drawWithCache { namesChart(series, texts, scale, row.toPx(), touched, colors) },
        ) {
            Column {
                names.forEachIndexed { i, name ->
                    Spacer(Modifier.fillMaxWidth().height(row).semantics { contentDescription = reading(name, series, i, ink.lang) })
                }
            }
            touched.value?.let { at ->
                Tooltip(names[at], series, at, ink.lang) { card, _ ->
                    val top = row.toPx() * at
                    val y = if (at < names.size / 2) top + row.toPx() else top - card.height
                    IntOffset((NameRoom + TextGap).roundToPx(), y.roundToInt())
                }
            }
        }
        Legend(series)
    }
}

private const val MIDDLE = 0.5f

/** The bars of [NamesChart], with a line for every step of the scale. */
@Suppress("LongParameterList")
private fun CacheDrawScope.namesChart(
    series: List<Series>, names: List<TextLayoutResult>, scale: Scale, row: Float, touched: MutableState<Int?>, colors: SiteColors,
): DrawResult {
    val left = NameRoom.toPx()
    val width = size.width - EndRoom.toPx() - left
    val bottom = row * names.size
    val thick = 11.dp.toPx() * row / 34.dp.toPx()
    val round = CornerRadius(2.dp.toPx())
    return onDrawBehind {
        mirrored {
            touched.value?.let { drawRect(colors.muted, Offset(left, row * it), Size(width, row)) }
            for (line in 0..AXIS_STEPS) {
                val x = left + width * line / AXIS_STEPS
                drawLine(colors.border, Offset(x, 0f), Offset(x, bottom), 1.dp.toPx())
            }
            series.forEachIndexed { s, one ->
                one.values.forEachIndexed { i, value ->
                    val top = row * (i + MIDDLE) + if (s == 0) -BarGap.toPx() / 2 - thick else BarGap.toPx() / 2
                    if (value > 0) drawRoundRect(one.color, Offset(left, top), Size(width * value / scale.top, thick), round)
                }
            }
        }
        names.forEachIndexed { i, name -> write(name, left - TextGap.toPx() - name.size.width / 2, row * (i + MIDDLE) - name.size.height / 2) }
        scale.numbers.forEachIndexed { i, number ->
            val half = number.size.width / 2f
            write(number, (left + width * i / AXIS_STEPS).coerceAtMost(size.width - half), bottom + 6.dp.toPx())
        }
    }
}

/** Which colour stands for what. */
@Composable
private fun Legend(series: List<Series>) = FlowRow(
    Modifier.fillMaxWidth().heightIn(min = LegendHeight), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    series.forEach {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(9.dp).background(it.color))
            Text(it.name, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The figures of the place that was touched, in a small card at [position]. */
@Composable
private fun Tooltip(
    name: String, series: List<Series>, at: Int, lang: AppLanguage, position: Density.(card: IntSize, box: IntSize) -> IntOffset,
) {
    val place = Modifier.layout { measurable, constraints ->
        val card = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val box = IntSize(constraints.maxWidth, constraints.maxHeight)
        layout(box.width, box.height) {
            val (x, y) = position(IntSize(card.width, card.height), box)
            card.placeRelative(x.coerceIn(0, max(0, box.width - card.width)), y.coerceIn(0, max(0, box.height - card.height)))
        }
    }
    Surface(place, MaterialTheme.shapes.large, siteColors.popover, border = BorderStroke(1.dp, siteColors.border)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val style = MaterialTheme.typography.bodySmall
            Text(name, style = style.copy(fontWeight = FontWeight.Medium))
            series.forEach {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.width(10.dp).height(3.dp).background(it.color))
                    Text(it.name, style = style, color = siteColors.mutedText)
                    Text(
                        Formatters.number(it.values[at], lang), style = style.copy(fontWeight = FontWeight.SemiBold).merge(TabularFigures),
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}
