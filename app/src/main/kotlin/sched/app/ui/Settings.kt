@file:OptIn(ExperimentalLayoutApi::class)

package sched.app.ui

import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import sched.app.kit.ActionButton
import sched.app.kit.Chip
import sched.app.kit.CloseGlyph
import sched.app.kit.GlyphButton
import sched.app.kit.Ink
import sched.app.kit.Measure
import sched.app.kit.Overlay
import sched.app.kit.Role
import sched.app.kit.Space
import sched.app.kit.Tone
import sched.app.kit.Txt
import sched.engine.Configure
import sched.engine.Setting
import sched.engine.Words

/**
 * Settings, drawn from the engine's descriptors: every setting in its section, then what the phone allows (each with its one
 * fix), then export and import. A new setting appears here without a line of screen code. Changes apply at once, with Undo.
 */
@Composable
fun SettingsScreen(screen: Screen) {
    BackHandler(onBack = screen::close)
    screen.version // read again after a change, and when the app comes back from the phone's settings
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri -> uri?.let(screen::exportTo) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(screen::importFrom) }
    Overlay {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt(Words.SETTINGS, Role.Title, Modifier.weight(1f))
            GlyphButton(Words.CLOSE, screen::close) { CloseGlyph() }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Measure.BottomStack)) {
            Setting.Section.entries.forEach { section ->
                Section(section.label)
                Setting.ALL.filter { it.section == section }.forEach { SettingRow(screen, it) }
            }
            Section(Words.SECTION_PHONE)
            screen.engine.requirements().forEach { status ->
                val r = status.requirement
                Row(Modifier.fillMaxWidth().padding(vertical = Space.S), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(r.label)
                        Txt(r.why, Role.Small, color = Ink.muted)
                    }
                    if (status.met) Txt(Words.READY, Role.Small, color = Ink.muted)
                    else ActionButton(r.fix.label, { screen.fix(r) })
                }
            }
            Section(Words.SECTION_DATA)
            DataRow(Words.EXPORT, Words.EXPORT_WHY) { save.launch(BACKUP_NAME) }
            DataRow(Words.IMPORT, Words.IMPORT_WHY) { load.launch(arrayOf("text/plain")) }
        }
    }
}

@Composable
private fun Section(label: String) = Txt(label, Role.Heading, Modifier.padding(top = Space.Xl, bottom = Space.S))

/** One setting: a time opens the phone's time picker; a number offers its few choices as chips. */
@Composable
private fun SettingRow(screen: Screen, setting: Setting<*>) {
    val ctx = LocalContext.current
    val values = screen.engine.settings()
    when (setting) {
        is Setting.Time -> Row(Modifier.fillMaxWidth().padding(vertical = Space.Xs), verticalAlignment = Alignment.CenterVertically) {
            val t = values[setting]
            Txt(setting.label, modifier = Modifier.weight(1f))
            ActionButton(screen.engine.show(setting, t), {
                TimePickerDialog(ctx, { _, h, m -> screen.run(Configure(setting, java.time.LocalTime.of(h, m))) }, t.hour, t.minute, screen.engine.clock24).show()
            })
        }
        is Setting.Number -> Column(Modifier.fillMaxWidth().padding(vertical = Space.Xs)) {
            val v = values[setting]
            Txt(setting.label)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                setting.choices.forEach { c -> Chip(screen.engine.show(setting, c), c == v, { screen.run(Configure(setting, c)) }) }
            }
        }
    }
}

@Composable
private fun DataRow(label: String, why: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = Space.S), verticalAlignment = Alignment.CenterVertically) {
        Txt(why, Role.Small, Modifier.weight(1f), Ink.muted)
        ActionButton(label, onClick, Tone.Quiet)
    }

private const val BACKUP_NAME = "scheduler-backup.txt"
