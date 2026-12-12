package sched.app.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import sched.engine.DayModel
import sched.engine.Engine
import sched.engine.Focus
import sched.engine.RequirementStatus
import sched.engine.Setting
import sched.engine.SettingsModel
import sched.engine.ToDoModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * What the screens read from the engine (BLUEPRINT: performance), each piece its own value: a day, the to-do list, a month, the
 * settings, today's date, the open question, what the phone allows. After a change or a new minute the pieces in use are worked
 * out again on the engine's own thread ([background]) and handed to the main thread ([onMain]); one equal to before is not
 * replaced, so nothing that shows it is redrawn. An edit to Thursday redraws Thursday; a new minute redraws today; a message
 * redraws no day at all. The main thread only draws.
 *
 * A piece is worked out on the spot the first time a screen asks for it, and kept from then on; days far from the one in view
 * are let go ([around]). Two days on either side of the one in view are prepared ahead on the engine's thread, so a day swiped
 * to is already there and nothing is worked out on the main thread mid-swipe.
 */
internal class Reads(
    private val engine: Engine, private val background: (() -> Unit) -> Unit, private val onMain: (() -> Unit) -> Unit,
) {
    private val days = HashMap<LocalDate, MutableState<DayModel>>()
    private val months = HashMap<YearMonth, MutableState<Map<LocalDate, Int>>>()
    private var toDo: MutableState<ToDoModel>? = null
    private var settings: MutableState<SettingsModel>? = null
    private val today = mutableStateOf(engine.today())
    private val asking = mutableStateOf(engine.asking())
    private val requirements = mutableStateOf(engine.requirements())
    private val theme = mutableStateOf(engine.settings()[Setting.THEME])

    /** For the few reads not kept here (the open form, a list's times): moved on after each refresh, so they follow too. */
    private val version = mutableIntStateOf(0)

    fun day(d: LocalDate): DayModel = days.getOrPut(d) { mutableStateOf(engine.dayModel(d)) }.value
    fun month(ym: YearMonth): Map<LocalDate, Int> = months.getOrPut(ym) { mutableStateOf(engine.month(ym)) }.value
    fun toDo(): ToDoModel = (toDo ?: mutableStateOf(engine.toDo()).also { toDo = it }).value
    fun settings(): SettingsModel = (settings ?: mutableStateOf(engine.settingsModel()).also { settings = it }).value
    fun today(): LocalDate = today.value
    fun asking(): Focus.Asking? = asking.value
    fun requirements(): List<RequirementStatus> = requirements.value
    fun theme(): String = theme.value

    /** A read kept live instead (the form's model, a time in a list): it follows every refresh. */
    fun <T> live(get: () -> T): T { version.intValue; return get() }

    /**
     * The day in view is [day]: the days beside it are worked out ahead on the engine's thread, and days more than [KEPT] from
     * it and from today are let go.
     */
    fun around(day: LocalDate) {
        val now = today.value
        days.keys.filter { far(it, day) && far(it, now) }.forEach(days::remove)
        // Two each side: the pager draws the next day the moment a swipe passes halfway, so the one after it must be ready too,
        // or it would be worked out on the main thread in the middle of the swipe.
        val wanted = (-AHEAD..AHEAD).map { day.plusDays(it.toLong()) }.filter { it !in days }
        if (wanted.isEmpty()) return
        background {
            val made = wanted.associateWith(engine::dayModel)
            onMain { made.forEach { (d, m) -> days.getOrPut(d) { mutableStateOf(m) } } }
        }
    }

    /**
     * After a change or a new minute: every piece in use worked out again on the engine's thread, then set on the main thread,
     * where an equal value changes nothing. [then] runs after, on the main thread.
     */
    fun refresh(then: () -> Unit = {}) {
        val dayKeys = days.keys.toList()
        val monthKeys = months.keys.toList()
        val wantToDo = toDo != null
        val wantSettings = settings != null
        background {
            val d = dayKeys.associateWith(engine::dayModel)
            val m = monthKeys.associateWith(engine::month)
            val td = if (wantToDo) engine.toDo() else null
            val st = if (wantSettings) engine.settingsModel() else null
            val t = engine.today()
            val a = engine.asking()
            val r = engine.requirements()
            val th = engine.settings()[Setting.THEME]
            onMain {
                d.forEach { (k, v) -> days[k]?.value = v }
                m.forEach { (k, v) -> months[k]?.value = v }
                if (td != null) toDo?.value = td
                if (st != null) settings?.value = st
                today.value = t; asking.value = a; requirements.value = r; theme.value = th
                version.intValue++
                then()
            }
        }
    }

    private fun far(a: LocalDate, b: LocalDate) = abs(ChronoUnit.DAYS.between(a, b)) > KEPT

    private companion object {
        /** Days kept on either side of the one in view and of today. */
        const val KEPT = 3
        /** Days prepared on either side of the one in view. */
        const val AHEAD = 2
    }
}
