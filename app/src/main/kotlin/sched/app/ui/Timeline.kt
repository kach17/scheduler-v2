@file:OptIn(ExperimentalLayoutApi::class)

package sched.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import sched.app.kit.Block
import sched.app.kit.CheckGlyph
import sched.app.kit.Chip
import sched.app.kit.Ink
import sched.app.kit.KindGlyph
import sched.app.kit.Lines
import sched.app.kit.Measure
import sched.app.kit.Role
import sched.app.kit.Space
import sched.app.kit.Txt
import sched.engine.Moment
import sched.engine.Occurrence
import sched.engine.Views
import sched.engine.Words
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private const val PAGES = 20_001
private const val TODAY_PAGE = PAGES / 2

/**
 * The days, side by side: swiping turns the day, and the day in view is always [Screen.day] (decision 10). A change of day from
 * anywhere else (a reply, the chip, the month) turns the pager to it.
 */
@Composable
fun Days(screen: Screen, modifier: Modifier = Modifier) {
    val base = remember { LocalDate.now() }
    fun pageOf(d: LocalDate) = (TODAY_PAGE + ChronoUnit.DAYS.between(base, d)).toInt().coerceIn(0, PAGES - 1)
    val pager = rememberPagerState(initialPage = pageOf(screen.day)) { PAGES }
    LaunchedEffect(screen.day) {
        val target = pageOf(screen.day)
        if (pager.currentPage == target) return@LaunchedEffect
        if (kotlin.math.abs(pager.currentPage - target) > 3) pager.scrollToPage(target) else pager.animateScrollToPage(target)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { screen.showDay(base.plusDays((it - TODAY_PAGE).toLong())) }
    }
    HorizontalPager(pager, modifier, beyondViewportPageCount = 1) { page -> Day(screen, base.plusDays((page - TODAY_PAGE).toLong())) }
}

/** One day: what has no time at the top (today only), then the hours with their blocks and, today, the now-line. */
@Composable
private fun Day(screen: Screen, date: LocalDate) {
    screen.version // read again after every change and every minute
    val today = LocalDate.now()
    val occurrences = screen.engine.day(date)
    val lanes = Views.lanes(occurrences)
    val anytime = if (date == today) screen.engine.anytime() else emptyList()
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val hourPx = with(density) { Measure.Hour.toPx() }
    val highlighted = lanes.firstOrNull { it.occurrence.id == screen.highlight }

    // Where the day opens: today at the now-line, another day at its first block, else the start of the waking day;
    // a block just added or changed is scrolled into view.
    LaunchedEffect(date, highlighted?.occurrence?.start) {
        val at = highlighted?.occurrence?.start?.time
            ?: if (date == today) LocalTime.now().minusHours(1)
            else lanes.firstOrNull()?.occurrence?.start?.time ?: screen.engine.settings().dayStart
        scroll.animateScrollTo(((at.hour * 60 + at.minute) * hourPx / 60).toInt())
    }
    LaunchedEffect(screen.highlight) { if (screen.highlight != null) { delay(PULSE_MS); screen.clearHighlight() } }

    Column(Modifier.fillMaxSize()) {
        if (occurrences.isEmpty() && anytime.isEmpty()) Txt(Words.NOTHING_PLANNED, Role.Small, Modifier.padding(horizontal = Space.L), Ink.muted)
        if (anytime.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(horizontal = Space.L, vertical = Space.S), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            anytime.forEach { item -> Chip(item.title, false, { screen.openItem(Occurrence(item, null, null, false, false)) }) { KindGlyph(item.kind.glyph) } }
        }
        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(Measure.Hour * 24 + Measure.BottomStack)
                .pointerInput(date) {
                    detectTapGestures { p ->
                        // Empty time was tapped: one form at that time, to the quarter hour.
                        val minute = ((p.y / hourPx) * 60).toInt().coerceIn(0, 24 * 60 - 1) / 15 * 15
                        screen.openNew(date, LocalTime.of(minute / 60, minute % 60))
                    }
                }) {
                val laneArea = maxWidth - Measure.Gutter - Space.L
                for (h in 0 until 24) Row(Modifier.offset(y = Measure.Hour * h).fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Txt(screen.engine.clock(Moment.of(date, LocalTime.of(h, 0))), Role.Small, Modifier.width(Measure.Gutter).padding(start = Space.S), Ink.muted)
                    Box(Modifier.padding(top = Space.S).height(Measure.Hairline).fillMaxWidth().background(Lines.hour))
                }
                val now = Moment.of(java.time.LocalDateTime.now())
                for (lane in lanes) {
                    val o = lane.occurrence
                    val start = o.start ?: continue
                    val top = Measure.Hour * (start.time.hour * 60 + start.time.minute) / 60
                    val tall = maxOf(Measure.Hour * minOf(o.item.length, 24 * 60) / 60, Measure.BlockMin)
                    val width = laneArea / lane.of
                    val past = o.span!!.end <= now
                    Block(o.id == screen.highlight, o.done || o.skipped || past, { screen.openItem(o) },
                        Modifier.offset(x = Measure.Gutter + width * lane.index, y = top).width(width - Space.Xs).height(tall)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Xs)) {
                            if (o.done) CheckGlyph() else KindGlyph(o.item.kind.glyph)
                            Txt(o.item.title, Role.Small, lines = 1)
                        }
                    }
                }
                if (date == today) {
                    val t = LocalTime.now()
                    Box(Modifier.offset(x = Measure.Gutter, y = Measure.Hour * (t.hour * 60 + t.minute) / 60)
                        .width(laneArea).height(Measure.NowLine).background(Lines.now))
                }
            }
        }
    }
}

private const val PULSE_MS = 2_000L
