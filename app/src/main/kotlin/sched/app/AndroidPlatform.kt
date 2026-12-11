package sched.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.view.accessibility.AccessibilityManager
import sched.app.ui.Platform
import sched.app.ui.VoiceControl
import sched.engine.Input
import sched.engine.Requirement

/** The phone behind [Platform]: shared preferences, the permission fixes, the speech recognizer, the content resolver. */
class AndroidPlatform(private val activity: Activity) : Platform {
    private val prefs = activity.getSharedPreferences("screen", Context.MODE_PRIVATE)
    private val fixes = Fixes(activity)

    override fun flag(name: String) = prefs.getBoolean(name, false)
    override fun setFlag(name: String) { prefs.edit().putBoolean(name, true).apply() }
    override val micAllowed get() = activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    override fun fix(r: Requirement) = fixes.apply(r)

    override fun voice(hearing: (String) -> Unit, level: (Float) -> Unit, heard: (Input) -> Unit): VoiceControl = Voice(activity, object : Voice.Listener {
        override fun hearing(words: String) = hearing(words)
        override fun level(level: Float) = level(level)
        override fun heard(input: Input) = heard(input)
    })

    override fun whenQuiet(then: () -> Unit) = App.of(activity).speaker.whenQuiet(then)
    override val screenReader get() = activity.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled

    override fun readTime(millis: Int, hasButton: Boolean): Int {
        val flags = AccessibilityManager.FLAG_CONTENT_TEXT or if (hasButton) AccessibilityManager.FLAG_CONTENT_CONTROLS else 0
        return activity.getSystemService(AccessibilityManager::class.java).getRecommendedTimeoutMillis(millis, flags)
    }

    override fun write(uri: Uri, text: String) =
        try { activity.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } != null } catch (e: Exception) { false }

    override fun read(uri: Uri): String? =
        try { activity.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } } catch (e: Exception) { null }
}
