package sched.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import sched.engine.Requirement

/** Each requirement's one fix: ask for the permission, or open the page of the phone's settings where it is turned on. */
class Fixes(private val activity: Activity) {
    private val prefs = activity.getSharedPreferences("fixes", Context.MODE_PRIVATE)

    fun apply(r: Requirement) = when (r) {
        Requirement.MICROPHONE -> ask(Manifest.permission.RECORD_AUDIO)
        Requirement.NOTIFICATIONS -> ask(Manifest.permission.POST_NOTIFICATIONS)
        Requirement.EXACT_ALARMS -> open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${activity.packageName}")))
        Requirement.SPEECH_PACK -> open(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
    }

    /** Asks once; after a refusal Android stops asking, so the app's settings page opens instead. */
    private fun ask(permission: String) {
        if (activity.shouldShowRequestPermissionRationale(permission) || !prefs.getBoolean(permission, false)) {
            prefs.edit().putBoolean(permission, true).apply()
            activity.requestPermissions(arrayOf(permission), 1)
        } else {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}")))
        }
    }

    /** Some phones lack a given settings page: then the app's own page, which every phone has. */
    private fun open(intent: Intent) {
        try { activity.startActivity(intent) }
        catch (e: RuntimeException) { activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}"))) }
    }
}
