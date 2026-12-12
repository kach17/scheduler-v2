package sched.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDateTime
import sched.engine.Words

/**
 * When the app closes unexpectedly, what happened is kept on the phone (nothing leaves it), and the next time the app opens it
 * offers to share it, once: so a crash can be fixed from its exact place. The phone's own crash handling still runs after.
 */
object Crashes {
    /** Keeps the next crash. Called once, as the app starts. */
    fun keep(context: Context) {
        file = File(context.filesDir, FILE)
        version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            write(thread.name, error)
            before?.uncaughtException(thread, error)
        }
    }

    /** A failure the app survived (a step on the engine's thread): kept the same way, and offered the same way next time. */
    fun record(error: Throwable) = write(Thread.currentThread().name, error)

    /** Slow frames, as the debug build counted them: added to what is shared, so lag can be found as a crash can. */
    @Volatile var slow: String = ""

    private var file: File? = null
    private var version: String? = null

    private fun write(thread: String, error: Throwable) {
        try {
            val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }
            val frames = slow.takeIf { it.isNotBlank() }?.let { "\n\nSlow frames:\n$it" }.orEmpty()
            file?.writeText("${LocalDateTime.now()} · $version · Android ${android.os.Build.VERSION.RELEASE} · $thread\n\n$trace$frames")
        } catch (_: Throwable) {
            // Keeping it must never get in the way of the phone's own handling.
        }
    }

    /** If the app closed unexpectedly last time, offers to share what happened; either way it is offered only once. */
    fun offer(activity: Activity) {
        val file = file(activity)
        if (!file.exists()) return
        val details = runCatching { file.readText() }.getOrNull()
        file.delete()
        if (details.isNullOrBlank()) return
        AlertDialog.Builder(activity)
            .setMessage(Words.CRASHED)
            .setPositiveButton(Words.SHARE) { _, _ ->
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, details)
                activity.startActivity(Intent.createChooser(send, null))
            }
            .setNegativeButton(Words.NOT_NOW, null)
            .show()
    }

    private fun file(context: Context) = File(context.filesDir, FILE)
    private const val FILE = "last-crash.txt"
}
