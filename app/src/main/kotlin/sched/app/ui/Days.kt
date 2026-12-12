package sched.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import sched.app.kit.Block
import sched.app.kit.Chevron
import sched.app.kit.Group
import sched.app.kit.ValueRow
import sched.app.kit.Emphasis
import sched.app.kit.Glyph
import sched.app.kit.JUST_HAPPENED_MS
import sched.app.kit.countRebuild
import sched.app.kit.Placed
import sched.app.kit.glide
import sched.app.kit.TimelineSurface
import sched.app.kit.rememberGlide
import sched.engine.Occurrence
import sched.engine.BlockModel
import sched.engine.BlockState
import sched.engine.FormDraft
import sched.engine.Look
import sched.engine.Mode
import sched.engine.Words
import sched.engine.minuteOfDay
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private const val PAGES = 20_001
private const val TODAY_PAGE = PAGES / 2

/**
 * The days, side by side: swiping turns the day, and the day in view is always [Screen.day] (decision 10). A change of day
 * from anywhere else (a reply, Today, the month) turns the pager to it.
 */
@Composable
fun Days(screen: Screen) {
    val base = remember { screen.today }
    fun pageOf(d: LocalDate) = (TODAY_PAGE + ChronoUnit.DAYS.between(base, d)).toInt().coerceIn(0, PAGES - 1)
    fun dayOf(page: Int): LocalDate = base.plusDays((page - TODAY_PAGE).toLong())
    val pager = rememberPagerState(initialPage = pageOf(screen.day)) { PAGES }
    val spec = rememberGlide()
    // A day chosen elsewhere: the pager glides to it, a day at a time being one step. Followed here rather than read while
    // drawing, so the day in view changing halfway through a swipe redraws nothing; and the days beside it are prepared ahead.
    LaunchedEffect(pager) {
        snapshotFlow { screen.day }.collectLatest { d ->
            screen.prepareAround(d)
            val target = pageOf(d)
            if (pager.targetPage != target) glide(pager.currentPage, target, step = 1, { pager.scrollToPage(it) }) { pager.animateScrollToPage(it, animationSpec = spec) }
        }
    }
    // The day in view is the one the pager is heading for: it changes as a swipe passes halfway, not after it settles, so the
    // title changes with the finger.
    LaunchedEffect(pager) { snapshotFlow { pager.targetPage }.collect { screen.showDay(dayOf(it)) } }
    // Gesture: SWIPE_DAY
    HorizontalPager(pager, beyondViewportPageCount = 1) { page -> Day(screen, dayOf(page)) }
}

/**
 * One day, from its screen model: only what is still ahead on today, starting at now; another day's waking hours. Each block's
 * state is the shared [Look]: selected while its form is open (or the slot a new item will take), a pulse when it has just
 * changed, stepped back when past or done. The timeline scrolls a focused block into view itself.
 */
@Composable
private fun Day(screen: Screen, date: LocalDate) {
    countRebuild("day")
    val model = screen.dayModel(date)
    val draft = screen.forms.draft.takeIf { screen.mode == Mode.Editing }
    val openId = draft?.id
    val ghost = draft?.takeIf { it.id == null && it.date == date && it.time != null }
    val today = date == screen.today
    LaunchedEffect(screen.highlight) { if (screen.highlight != null) { delay(JUST_HAPPENED_MS); screen.clearHighlight() } }

    val focus = model.blocks.firstOrNull { it.occurrence.id == (openId ?: screen.highlight) }?.start ?: ghost?.time?.minuteOfDay
    // The first time a block that can be finished is on screen, the dock says how to finish it.
    val canFinish = today && model.blocks.any { it.finishable }
    LaunchedEffect(canFinish) { if (canFinish) screen.finishable() }
    // Every day ends: the next day and its first thing, one row at the foot.
    val e = model.ending
    val ending: @Composable () -> Unit = { Group(null, listOf(e)) { _, shape -> ValueRow(e.label, null, shape, screen::nextDay, e.detail, chevron = Chevron.Forward) } }
    // The same block across a change: its item, and which of that item's blocks today it is (a repeat can show twice).
    val nth = HashMap<Long, Int>()
    val placed = model.blocks.map { Placed(it, it.start, it.minutes, it.lane, it.lanes, id = it.occurrence.id to nth.merge(it.occurrence.id, 1, Int::plus)) } +
        listOfNotNull(ghost?.let { g -> Placed(g, g.time!!.minuteOfDay, g.length, 0, 1, id = NEW_ITEM) })
    TimelineSurface(
        model.fromHour, screen::hour, model.now, model.opensAt, model.sleep.map { it.from until it.to },
        focus = focus, home = if (today) screen.backToNow else 0, onAway = { if (today) screen.scrolled(it) },
        emptyAction = Words.NEW_ITEM, onEmpty = { minute -> screen.openNew(date, LocalTime.of(minute / 60, minute % 60)) },
        items = placed,
        ending = ending,
        // The block turned into its open form is that form for now (Motion: [becomes]).
        shown = { p -> (p.key as? BlockModel)?.let { blockOrigin(it.occurrence) != screen.becoming } ?: true },
    ) { p ->
        when (val b = p.key) {
            is BlockModel -> Block(
                look = when {
                    b.occurrence.id == openId -> Look.SELECTED
                    draft != null -> Look.STEPPED_BACK
                    b.occurrence.id == screen.highlight -> Look.JUST_HAPPENED
                    b.state == BlockState.DONE || b.state == BlockState.PAST -> Look.STEPPED_BACK
                    else -> Look.REST
                },
                emphasis = when (b.state) { BlockState.NEXT -> Emphasis.Next; BlockState.RUNNING -> Emphasis.Running; else -> Emphasis.None },
                glyph = Glyph.markOf(b.glyph, b.state == BlockState.DONE),
                title = b.title, time = b.time, progress = b.progress,
                onClick = { screen.openItem(b.occurrence) },
                onFinish = if (b.finishable) ({ screen.finish(b.occurrence) }) else null, finishLabel = Words.FINISH,
                becomes = blockOrigin(b.occurrence),
            )
            // The new item comes in where it was tapped, as anything new on the day does.
            is FormDraft -> Box(Modifier.fillMaxSize()) {
                Block(Look.SELECTED, Emphasis.None, Glyph.markOf(b.kind.glyph, false), b.title.ifBlank { Words.NEW_ITEM }, screen.clock(b.time!!), null, {})
            }
            else -> {}
        }
    }
}

/** A block as the item that turns into its form, and back into the block wherever it is by then (Motion: [becomes]). */
internal fun blockOrigin(o: Occurrence): Any = "block" to sameAcross(o)
/** A row (to-do, an answer) as the item that turns into its form. */
internal fun rowOrigin(o: Occurrence): Any = "row" to sameAcross(o)
/** The same item after a change of time: a one-off by its item; a repeat's occurrence by its own slot, which a move keeps. */
private fun sameAcross(o: Occurrence): Any = if (o.item.repeat == null) o.id else o.target
/** The new item's placeholder block, while its form is open. */
private val NEW_ITEM = Any()
