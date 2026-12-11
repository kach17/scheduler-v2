package sched.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import org.junit.Test
import sched.engine.Held
import sched.engine.Output
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The widget's states (SCREENS.md, Widget), drawn from the real layout on the real engine, saved to app/build/screenshots with
 * the app's: the medium size in light by default, every size in light and dark with `-Pshots=all`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetShots(private val state: String, private val size: Widgets.Size, private val look: String) {

    @Test
    fun shot() {
        if (look == "dark") RuntimeEnvironment.setQualifiers("+night")
        val context = RuntimeEnvironment.getApplication()
        val s = Stage()
        if (state != "empty") s.add("call mom at 9am", "dentist appointment at 11am", "gym at 6pm")
        when (state) {
            "before" -> s.at(8, 20)
            "during" -> s.at(9, 10)
            "waiting" -> s.at(9, 45)
        }
        val engine = s.engine
        val views = Widgets.build(context, engine.phone(Held(), fresh = true).outputs.filterIsInstance<Output.DrawWidget>().single().widget, size)
        val view: View = views.apply(context, FrameLayout(context))
        val density = context.resources.displayMetrics.density
        val w = (size.dp.width * density * SCALE).toInt()
        val h = (size.dp.height * density * SCALE).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val out = File("build/screenshots/widget-$state-${size.name.lowercase()}-$look.png").apply { parentFile?.mkdirs() }
        out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        /** Launchers give widgets more than their minimum; drawn a little larger, as on a phone. */
        private const val SCALE = 1.4f

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}-{2}")
        fun params(): List<Array<Any>> =
            if (System.getProperty("shots") == "all") listOf("before", "during", "waiting", "empty").flatMap { st ->
                Widgets.Size.entries.flatMap { sz -> listOf("light", "dark").map { arrayOf<Any>(st, sz, it) } }
            }
            else listOf("before", "waiting").map { arrayOf<Any>(it, Widgets.Size.MEDIUM, "light") }
    }
}
