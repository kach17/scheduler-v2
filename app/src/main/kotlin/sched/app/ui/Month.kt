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
 * Choosing a day (SCREENS.md, Month). Opens on the month of the day in view, that day selected. A day closes it and turns to
 * that day; Today closes it at the now-line (decision 11); Back (the screen's one rule) or a tap outside closes it and nothing moves.
 */
@Composable
fun MonthOverlay(screen: Screen) {
    var ym by remember { mutableStateOf(YearMonth.from(screen.day)) }
    val counts = screen.month(ym)
    val today = screen.today
    // Weeks start on Monday; the grid shows whole weeks.
    val first = ym.atDay(1)
    val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
    val weeks = ((first.dayOfWeek.value - 1) + ym.lengthOfMonth() + 6) / 7
    val cells = (0 until weeks * 7).map { i ->
        val d: LocalDate = start.plusDays(i.toLong())
        val n = counts[d] ?: 0
        Cell(
            d.dayOfMonth.toString(), "${screen.label(d)}, ${Words.things(n)}", YearMonth.from(d) == ym, d == screen.day, d == today, d < today,
            n.coerceAtMost(3), onClick = { screen.chooseDay(d) },
        )
    }
    MonthPanel(
        Words.month(ym), Words.PREVIOUS, Words.NEXT_MONTH, { by -> ym = ym.plusMonths(by.toLong()) },
        if (screen.day != today) Words.TODAY else null, screen::monthToday,
        DayOfWeek.entries.map(Words::weekdayLetter), cells, onOutside = screen::close,
    )
}
