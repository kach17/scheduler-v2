package sched.app

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import android.util.Log
import androidx.metrics.performance.JankStats

/**
 * The runtime made visible in debug builds (ARCHITECTURE.md, Contracts), since what threads, lifetimes and cost do cannot be
 * seen by reading the code: the main thread touching the disk or the network flashes the screen's edge red and is logged; a
 * leaked resource or screen is logged (and LeakCanary, debug only, names what holds a screen that has closed); slow frames are
 * counted and go with a crash report. Release builds do none of this.
 */
object DebugWatch {
    fun on(context: Context): Boolean = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** As the app starts. */
    fun start(context: Context) {
        if (!on(context)) return
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().penaltyFlashScreen().build())
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().detectActivityLeaks().penaltyLog().build())
    }

    /**
     * The one place the main thread may read the disk: as the app starts, before the first frame (the saved data and the few
     * settings flags). Allowed here by name, so anything else that reads it shows.
     */
    fun <T> starting(read: () -> T): T {
        val before = StrictMode.allowThreadDiskReads()
        return try { read() } finally { StrictMode.setThreadPolicy(before) }
    }

    /** Counts the slow frames of [activity] while it is open. */
    fun frames(activity: Activity) {
        if (!on(activity)) return
        JankStats.createAndTrack(activity.window) { frame ->
            if (!frame.isJank) return@createAndTrack
            val ms = frame.frameDurationUiNanos / 1_000_000
            slow += 1
            worst = maxOf(worst, ms)
            Log.w(TAG, "slow frame: $ms ms ${frame.states}")
            Crashes.slow = "$slow slow frames this run, the worst $worst ms"
        }
    }

    private var slow = 0
    private var worst = 0L
    private const val TAG = "sched-frames"
}
