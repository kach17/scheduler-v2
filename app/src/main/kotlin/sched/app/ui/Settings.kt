package sched.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import sched.app.kit.LayerScreen
import sched.app.kit.Role
import sched.app.kit.Space
import sched.app.kit.Txt
import sched.engine.Effect
import sched.engine.Words

/**
 * Settings (SCREENS.md), drawn from the settings model with the same rows as everywhere: what needs setting up shows only while
 * it does; each setting is one row that shows its value, chosen in place or in a dialog. Changes apply at once and say nothing:
 * the row shows the new value, and changes it back.
 */
@Composable
fun SettingsScreen(screen: Screen) {
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri -> uri?.let(screen::exportTo) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(screen::importFrom) }
    val model = screen.settingsModel()
    // Choosing a file needs the screen's launchers; every other effect goes where every row's effect goes.
    fun effect(e: Effect) = when (e) {
        Effect.Export -> save.launch(BACKUP_NAME)
        Effect.Import -> load.launch(arrayOf("text/plain"))
        else -> screen.apply(e)
    }
    LayerScreen(Words.SETTINGS, Words.BACK, screen::close, bottom = { MessageArea(screen) }) { body ->
        // Gesture: SCROLL
        Column(body.verticalScroll(rememberScrollState()).padding(start = Space.L, end = Space.L, bottom = Space.Xl)) {
            model.groups.forEach { g -> Rows(g.label, g.rows, screen.clock24, ::effect, busy = screen.fixing?.let { "fix:${it.name}" }) }
            Txt(model.footer, Role.Quiet, Modifier.padding(start = Space.L, top = Space.Xl))
        }
    }
}

private const val BACKUP_NAME = "scheduler-backup.txt"
