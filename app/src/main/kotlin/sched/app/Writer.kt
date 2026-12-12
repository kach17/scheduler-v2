package sched.app

import sched.engine.Words
import sched.engine.Notice
import android.content.BroadcastReceiver
import android.os.Handler
import android.os.Looper
import sched.engine.Engine
import sched.engine.Input
import sched.engine.Reply
import java.util.concurrent.Executors

/**
 * The engine's own thread (ARCHITECTURE.md): every input is handled here, one at a time and in order, off the main thread,
 * and so is everything the engine's listeners do (the phone brought in line, the runner's calls). A reply comes back on the
 * main thread. Reads stay where they are: they come from a finished snapshot, so they never wait for a write.
 */
class Writer(private val engine: Engine) {
    private val thread = Executors.newSingleThreadExecutor { Thread(it, "engine") }
    private val main = Handler(Looper.getMainLooper())

    /**
     * Handles [input] on the engine's thread; [then] gets the reply on the main thread. A step that fails is kept for the next
     * start ([Crashes]) and answered with "Something went wrong" instead of taking the app down: one bad input is one message.
     */
    fun send(input: Input, then: (Reply) -> Unit = {}) = thread.execute {
        val reply = try { engine.handle(input) } catch (e: Exception) { failed(e) }
        main.post { then(reply) }
    }

    /** Runs [work] on the engine's thread, after anything already sent; a failure there is kept, not fatal. */
    fun later(work: () -> Unit) = thread.execute { try { work() } catch (e: Exception) { Crashes.record(e) } }

    private fun failed(e: Exception): Reply {
        Crashes.record(e)
        return Reply(null, Notice(Words.WENT_WRONG, failed = true), null)
    }

    /** For a receiver: [input] handled on the engine's thread, the process kept alive until it has been. */
    fun send(receiver: BroadcastReceiver, input: Input) = later(receiver, input) {}

    /**
     * For a receiver: [first] handled (if any), then [work], on the engine's thread; the phone keeps the process alive until
     * both have run. A receiver may ask this only once.
     */
    fun later(receiver: BroadcastReceiver, first: Input? = null, work: () -> Unit) {
        val pending = receiver.goAsync()
        thread.execute { try { first?.let(engine::handle); work() } catch (e: Exception) { Crashes.record(e) } finally { pending.finish() } }
    }
}
