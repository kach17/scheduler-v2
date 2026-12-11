package sched.app

import android.content.Context
import android.content.SharedPreferences

/**
 * What the app itself remembers about this phone, in one place: first run and hints seen, permissions already asked for, and
 * what the phone holds (a cache, rebuilt from the engine if lost). Never the person's data: that is the engine's.
 */
object Memory {
    fun of(context: Context): SharedPreferences = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    /** Earlier builds kept these in several files; nothing in them is needed now, so they are deleted. */
    fun clean(context: Context) = LEGACY.forEach { context.deleteSharedPreferences(it) }

    private const val NAME = "app"
    private val LEGACY = listOf("screen", "phone", "fixes", "widget")
}
