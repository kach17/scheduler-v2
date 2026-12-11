package sched.app

import android.app.Application
import android.content.Context
import android.util.Log
import sched.engine.Clock
import sched.engine.Engine
import sched.engine.Event
import sched.engine.Setting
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

    override fun onCreate() {
        super.onCreate()
        Notifications.channels(this)
        engine = Engine(TableStore(Db(this)), Clock { LocalDateTime.now() }, AndroidDevice(this)) { Log.e(TAG, "a listener failed", it) }
        phone = Phone(this, engine)
        speaker = Speaker(this)
        // After every change and every new minute: bring the alarms in line with the plan.
        engine.observe { phone.reconcile() }
        // Spoken replies only after a spoken command, and only while the setting is on.
        engine.events { if (it is Event.Speak && engine.settings()[Setting.SPOKEN]) speaker.say(it.line) }
    }

    companion object {
        fun of(context: Context): App = context.applicationContext as App
        private const val TAG = "sched"
    }
}
