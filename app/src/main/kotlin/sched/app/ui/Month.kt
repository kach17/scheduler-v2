package sched.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import sched.app.kit.ActionButton
import sched.app.kit.ChevronGlyph
import sched.app.kit.GlyphButton
import sched.app.kit.Ink
import sched.app.kit.Measure
import sched.app.kit.Overlay
import sched.app.kit.Role
import sched.app.kit.Space
import sched.app.kit.Tone
import sched.app.kit.Txt
import sched.engine.Words
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * Choosing a day. Opens on the month of the day in view, that day selected. A day closes it and turns to that day; Today in the
 * header closes it and shows today at the now-line (decision 11); Back closes it and nothing moves.
 */
@Composable
fun Month(screen: Screen) {
    var ym by remember { mutableStateOf(YearMonth.from(screen.day)) }
    BackHandler(onBack = screen::close)
    screen.version
    val counts = screen.engine.month(ym)
    val today = LocalDate.now()
    Overlay {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt(Words.month(ym), Role.Title, Modifier.weight(1f))
            GlyphButton(Words.PREVIOUS, { ym = ym.minusMonths(1) }) { ChevronGlyph(back = true) }
            GlyphButton(Words.NEXT_MONTH, { ym = ym.plusMonths(1) }) { ChevronGlyph() }
            if (screen.day != today) ActionButton(Words.TODAY, screen::monthToday, Tone.Plain)
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.L)) {
            DayOfWeek.entries.forEach { d -> Txt(Words.weekdayLetter(d), Role.Small, Modifier.weight(1f).padding(start = Space.S), Ink.muted) }
        }
        // Weeks start on Monday; the grid shows whole weeks.
        val first = ym.atDay(1)
        val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
        val weeks = ((first.dayOfWeek.value - 1) + ym.lengthOfMonth() + 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
            for (w in 0 until weeks) Row(Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val d = start.plusDays((w * 7 + i).toLong())
                    DayCell(d, inMonth = YearMonth.from(d) == ym, selected = d == screen.day, isToday = d == today,
                        marks = counts[d] ?: 0, onClick = { screen.chooseDay(d) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DayCell(d: LocalDate, inMonth: Boolean, selected: Boolean, isToday: Boolean, marks: Int, onClick: () -> Unit, modifier: Modifier) {
    val shape = CircleShape
    Box(modifier.aspectRatio(1f).padding(Space.Xs), contentAlignment = Alignment.Center) {
        var cell = Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).clickable(onClick = onClick)
        if (selected) cell = cell.background(Ink.accent)
        else if (isToday) cell = cell.border(Measure.Hairline, Ink.accent, shape)
        Box(cell, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(d.dayOfMonth.toString(), Role.Body, color = when {
                    selected -> Ink.background
                    inMonth -> Ink.main
                    else -> Ink.muted
                })
                // Days with something open carry a dot; colour is not the only sign (the dot is there or not).
                Box(Modifier.size(Space.Xs).clip(CircleShape).background(if (marks > 0) (if (selected) Ink.background else Ink.accent) else Ink.background.copy(alpha = 0f)))
            }
        }
    }
}
