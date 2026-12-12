package sched.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import sched.app.kit.Cell
import sched.app.kit.MonthPanel
import sched.engine.Words
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * Choosing a day (SCREENS.md, Top bar). Opens on the month of the day in view, that day selected. A day closes it and turns to
 * that day; Today (whenever the month or the day is not today's) brings the month and the day in view back to today and stays
 * open, so a day near today can be picked next; Back or a tap on the day below (the screen's one rule) closes it and nothing moves.
 */
@Composable
fun MonthPanelOf(screen: Screen) {
    var ym by remember { mutableStateOf(YearMonth.from(screen.day)) }
    val today = screen.today
    // Weeks start on Monday; the grid shows whole weeks. Any month can be drawn, so the one sliding out keeps its own days.
    fun cells(m: YearMonth): List<Cell> {
        val counts = screen.month(m)
        val first = m.atDay(1)
        val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
        val weeks = ((first.dayOfWeek.value - 1) + m.lengthOfMonth() + 6) / 7
        return (0 until weeks * 7).map { i ->
            val d: LocalDate = start.plusDays(i.toLong())
            val n = counts[d] ?: 0
            Cell(
                d.dayOfMonth.toString(), "${screen.label(d)}, ${Words.things(n)}", YearMonth.from(d) == m, d == screen.day, d == today, d < today,
                n.coerceAtMost(3), onClick = { screen.chooseDay(d) },
            )
        }
    }
    val away = screen.day != today || ym != YearMonth.from(today)
    MonthPanel(
        ym, { it.year * 12L + it.monthValue }, Words::month, ::cells,
        Words.PREVIOUS, Words.NEXT_MONTH, { by -> ym = ym.plusMonths(by.toLong()) },
        if (away) Words.TODAY else null, { ym = YearMonth.from(today); screen.monthToday() },
        DayOfWeek.entries.map(Words::weekdayLetter),
    )
}
