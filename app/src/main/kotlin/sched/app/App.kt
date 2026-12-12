package sched.app

import android.app.Application
import android.content.Context
import android.util.Log
import sched.engine.Clock
import sched.engine.Engine
import sched.engine.Event
import sched.engine.TableStore
import java.time.LocalDateTime

/** Creates the engine once for the whole process. Receivers and screens get it from here; nothing else makes one. */
class App : Application() {
    lateinit var engine: Engine
        private set
    lateinit var phone: Phone
        private set
    lateinit var speaker: Speaker
        private set
    /** The engine's one thread: every input goes through it. */
    lateinit var writer: Writer
        private set

    override fun onCreate() {
        super.onCreate()
        Crashes.keep(this)
        DebugWatch.start(this)
        // The one exception to "no disk on the main thread": the saved data, read once as the app starts (DebugWatch.starting).
        DebugWatch.starting { Memory.clean(this) }
        Notifications.channels(this)
        engine = DebugWatch.starting { Engine(TableStore(Db(this)), Clock { LocalDateTime.now() }, AndroidDevice(this)) { Log.e(TAG, "a listener failed", it) } }
        speaker = Speaker(this)
        val runner = Runner(this, speaker)
        phone = Phone(this, engine, runner)
        writer = Writer(engine)
        // Registered on the engine's thread, so even the first sync is off the main thread. From then on: after every
        // change and every new minute, the phone is brought in line; what each input tells the app to do, the runner does.
        writer.later {
            engine.observe { phone.reconcile() }
            engine.events { if (it is Event.Did) runner.run(it.outputs) }
        }
    }

    companion object {
        fun of(context: Context): App = context.applicationContext as App
        private const val TAG = "sched"
    }
}
