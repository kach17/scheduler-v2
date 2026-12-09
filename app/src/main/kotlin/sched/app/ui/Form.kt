@file:OptIn(ExperimentalLayoutApi::class)

package sched.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import sched.app.kit.ActionButton
import sched.app.kit.Chip
import sched.app.kit.DangerButton
import sched.app.kit.Field
import sched.app.kit.Ink
import sched.app.kit.KindGlyph
import sched.app.kit.Role
import sched.app.kit.Sheet
import sched.app.kit.Space
import sched.app.kit.Tone
import sched.app.kit.Txt
import sched.engine.Fields
import sched.engine.Kind
import sched.engine.Moment
import sched.engine.Occurrence
import sched.engine.Repeat
import sched.engine.Words
import java.time.LocalDate
import java.time.LocalTime

/** What the one form holds. Plain data: the sheet draws it, [Screen] saves it as one command. */
data class FormDraft(
    val id: Long?,
    /** For a repeating item: which occurrence was opened. */
    val at: Moment?,
    val kind: Kind,
    val title: String,
    val date: LocalDate,
    val time: LocalTime?,
    val minutes: Int?,
    val repeat: Repeat?,
    val deadline: Moment?,
    val remindBefore: Int?,
    val done: Boolean = false,
) {
    /** What stops it being saved, marked in place on the form. */
    fun problem(): String? = when {
        title.isBlank() -> Words.NEEDS_TITLE
        time == null && (kind.needsTime || repeat != null) -> Words.NEEDS_TIME
        else -> null
    }

    fun fields() = Fields(kind, title.trim(), time?.let { Moment.of(date, it) }, minutes, deadline, repeat, remindBefore)

    companion object {
        fun new(date: LocalDate, time: LocalTime?) = FormDraft(null, null, Kind.TASK, "", date, time, null, null, null, null)

        fun of(o: Occurrence) = FormDraft(
            o.id, if (o.item.repeat != null) o.at else null, o.item.kind, o.item.title, o.start?.date ?: LocalDate.now(), o.start?.time,
            o.item.minutes, o.item.repeat, o.item.deadline, o.item.remindBefore, o.done,
        )
    }
}

/** The open form, what it held when it opened (to tell whether closing discards anything), and what was discarded. */
class FormHolder {
    var draft by mutableStateOf<FormDraft?>(null); private set
    /** Saving was tried with something missing: the form marks it in place. */
    var tried by mutableStateOf(false); private set
    private var atOpen: FormDraft? = null
    private var discarded: FormDraft? = null

    fun open(d: FormDraft) { draft = d; atOpen = d; tried = false }
    fun edit(change: (FormDraft) -> FormDraft) { draft = draft?.let(change) }
    fun close() { draft = null; atOpen = null }

    /** Closed without saving. True when something was changed, so it can be offered back. */
    fun dismiss(): Boolean {
        val f = draft ?: return false
        draft = null
        if (f == atOpen) return false
        discarded = f
        return true
    }

    /** The discarded form, open again as it was left; closing it unchanged still counts as discarding. */
    fun restore(): FormDraft? = discarded?.also { draft = it; tried = false; discarded = null }

    /** The draft if it can be saved; otherwise null, and the form marks what is missing. */
    fun validated(): FormDraft? {
        val f = draft ?: return null
        if (f.problem() == null) return f
        tried = true
        return null
    }
}

private val LENGTHS = listOf(15, 30, 60, 90)

/** One form for adding and changing, titled with the day. Done comes first for an existing item. */
@Composable
fun FormSheet(screen: Screen) {
    val forms = screen.forms
    val f = forms.draft ?: return
    val ctx = LocalContext.current
    fun edit(change: (FormDraft) -> FormDraft) = forms.edit(change)
    Sheet(onDismiss = screen::dismissForm) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt(screen.engine.label(f.date), Role.Heading, Modifier.weight(1f))
            if (f.id != null && !f.done) ActionButton(Words.DONE, screen::doneForm, Tone.Main)
        }
        Field(f.title, { t -> edit { it.copy(title = t) } }, Words.ASK_TITLE,
            if (forms.tried && f.title.isBlank()) Words.NEEDS_TITLE else null, Modifier.padding(top = Space.M))

        FlowRow(Modifier.padding(top = Space.S), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            Kind.ALL.forEach { k -> Chip(Words.kind(k), f.kind == k, { edit { it.copy(kind = k) } }) { KindGlyph(k.glyph) } }
        }

        FlowRow(Modifier.padding(top = Space.S), horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.Center) {
            ActionButton(screen.engine.label(f.date), {
                DatePickerDialog(ctx, { _, y, m, d -> edit { it.copy(date = LocalDate.of(y, m + 1, d)) } }, f.date.year, f.date.monthValue - 1, f.date.dayOfMonth).show()
            })
            val t = f.time
            ActionButton(t?.let { screen.engine.clock(Moment.of(f.date, it)) } ?: Words.NO_TIME, {
                val start = t ?: LocalTime.of(9, 0)
                TimePickerDialog(ctx, { _, h, m -> edit { it.copy(time = LocalTime.of(h, m)) } }, start.hour, start.minute, screen.engine.clock24).show()
            })
            if (t != null && !f.kind.needsTime && f.repeat == null) Chip(Words.ANY_TIME, false, { edit { it.copy(time = null) } })
        }
        if (forms.tried && f.problem() == Words.NEEDS_TIME) Txt(Words.NEEDS_TIME, Role.Small, color = Ink.danger)

        if (f.time != null) {
            Txt(Words.LENGTH, Role.Small, Modifier.padding(top = Space.M), Ink.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                LENGTHS.forEach { m -> Chip(Words.minutes(m), f.minutes == m, { edit { it.copy(minutes = if (it.minutes == m) null else m) } }) }
            }
            Txt(Words.REPEATS, Role.Small, Modifier.padding(top = Space.M), Ink.muted)
            val current = Repeat.Preset.of(f.repeat)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                Repeat.Preset.entries.filter { it != Repeat.Preset.AS_IT_IS || current == Repeat.Preset.AS_IT_IS }.forEach { c ->
                    Chip(c.label, current == c, { edit { it.copy(repeat = c.repeat(it.date, it.repeat)) } })
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = Space.Xl), verticalAlignment = Alignment.CenterVertically) {
            if (f.id != null) DangerButton(Words.DELETE, screen::deleteForm)
            Spacer(Modifier.weight(1f))
            ActionButton(Words.SAVE, screen::saveForm, if (f.id == null || f.done) Tone.Main else Tone.Quiet)
        }
    }
}
