package sched.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import sched.app.Pickers
import sched.app.kit.ActionButton
import sched.app.kit.Caption
import sched.app.kit.ChoiceRow
import sched.app.kit.Ink
import sched.app.kit.Layer
import sched.app.kit.ListRow
import sched.app.kit.Role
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
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri -> uri?.let(screen::exportTo) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(screen::importFrom) }
    Layer(Words.SETTINGS, onClose = screen::close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = screen.stackHeight)) {
            Setting.Section.entries.forEach { section ->
                Caption(section.label)
                Setting.ALL.filter { it.section == section }.forEach { SettingRow(screen, it) }
            }
            Caption(Words.SECTION_PHONE)
            screen.requirements().forEach { status ->
                val r = status.requirement
                ListRow(r.label, r.why) {
                    if (status.met) Txt(Words.READY, Role.Small, color = Ink.muted) else ActionButton(r.fix.label, { screen.fix(r) })
                }
            }
            Caption(Words.SECTION_DATA)
            ListRow(Words.EXPORT, Words.EXPORT_WHY) { ActionButton(Words.EXPORT, { save.launch(BACKUP_NAME) }) }
            ListRow(Words.IMPORT, Words.IMPORT_WHY) { ActionButton(Words.IMPORT, { load.launch(arrayOf("text/plain")) }) }
        }
    }
}

/** One setting: a time opens the phone's time picker; a number offers its few choices as chips. */
@Composable
private fun SettingRow(screen: Screen, setting: Setting<*>) {
    val ctx = LocalContext.current
    val values = screen.settings()
    when (setting) {
        is Setting.Time -> ListRow(setting.label) {
            val t = values[setting]
            ActionButton(screen.engine.show(setting, t), { Pickers.time(ctx, t, screen.engine.clock24) { screen.run(Configure(setting, it)) } })
        }
        is Setting.Number -> ChoiceRow(setting.label, setting.choices, { it == values[setting] }, { screen.engine.show(setting, it) }, { screen.run(Configure(setting, it)) })
    }
}

private const val BACKUP_NAME = "scheduler-backup.txt"
