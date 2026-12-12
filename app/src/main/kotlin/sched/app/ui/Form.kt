package sched.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import sched.app.kit.Actions
import sched.app.kit.Sheet
import sched.app.kit.MessageBar
import sched.app.kit.Field
import sched.app.kit.rememberLatest
import sched.engine.FormDraft
import sched.engine.Words

/** The open form: what it holds, what it held when it opened, whether More is open, and what was discarded. */
class FormHolder {
    var draft by mutableStateOf<FormDraft?>(null); private set
    var opened by mutableStateOf<FormDraft?>(null); private set
    var moreOpen by mutableStateOf(false); private set
    /** Saving was tried with something missing: the form marks it in place. */
    var tried by mutableStateOf(false); private set
    private var discarded: FormDraft? = null

    fun open(d: FormDraft) { draft = d; opened = d; tried = false; moreOpen = false }
    fun edit(change: (FormDraft) -> FormDraft) { draft = draft?.let(change) }
    fun set(d: FormDraft) { if (draft != null) draft = d }
    fun toggleMore() { moreOpen = !moreOpen }
    fun close() { draft = null; opened = null }

    /** Closed without saving. True when something was changed, so it can be offered back. */
    fun dismiss(): Boolean {
        val f = draft ?: return false
        val changed = f != opened
        draft = null
        if (changed) discarded = f
        return changed
    }

    /** The discarded form, open again as it was left. */
    fun restore(): FormDraft? = discarded?.also { draft = it; tried = false; discarded = null }

    /** Kept across Android closing the app (BLUEPRINT: surviving): the draft, what it held when opened, and More. */
    fun saved(): Map<String, String> {
        val d = draft ?: return emptyMap()
        val o = opened ?: d
        return d.saved().mapKeys { "draft.${it.key}" } + o.saved().mapKeys { "opened.${it.key}" } + ("more" to "$moreOpen")
    }

    /** The form kept by [saved], open again as it was left. False if there was none, or it cannot be read. */
    fun restore(m: Map<String, String>): Boolean {
        fun part(p: String) = m.filterKeys { it.startsWith(p) }.mapKeys { it.key.removePrefix(p) }
        val d = FormDraft.restore(part("draft.")) ?: return false
        draft = d; opened = FormDraft.restore(part("opened.")) ?: d; moreOpen = m["more"] == "true"; tried = false
        return true
    }

    /** The draft if it can be saved; otherwise null, and the form marks what is missing. */
    fun validated(): FormDraft? {
        val f = draft ?: return null
        if (f.problem() == null) return f
        tried = true
        return null
    }
}

/**
 * The one form for adding and changing (SCREENS.md, Dock), in the dock's place: the title and the form model's rows in one
 * group, More opening in place, and one row of buttons with one primary. The rows work like every other row ([Rows]).
 */
@Composable
fun FormSheet(screen: Screen) {
    // While it closes, it is still drawn as it last was, so it can turn back into its item.
    val m = rememberLatest(screen.formModel()) ?: return
    // The item it was opened from, kept for as long as this form is drawn: it closes back into it.
    val from = remember { screen.becoming }
    val forms = screen.forms
    val focus = remember { FocusRequester() }
    val adding = forms.draft?.id == null
    LaunchedEffect(Unit) { if (adding) focus.requestFocus() }

    // The dock grew into the form, so a reply that keeps the form open (a save that could not go through) is said here, and a ring.
    val said = message(screen, shown = screen.formSays)
    Sheet(null, onClose = screen::close, spoken = m.spoken, becomes = from, actions = {
        MessageBar(said)
        Actions(m.primary.label, screen::primary, m.secondary?.label, screen::secondary, if (m.moreOpen && m.canDelete) Words.DELETE else null, screen::deleteForm)
    }) {
        Rows(null, m.rows, screen.clock24, screen::apply) { shape ->
            Field(m.title, { t -> forms.edit { it.copy(title = t) } }, Words.TITLE, shape, problem = m.titleProblem, focus = focus)
        }
    }
}
