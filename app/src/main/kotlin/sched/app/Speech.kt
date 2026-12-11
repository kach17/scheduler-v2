package sched.app

import sched.app.ui.VoiceControl
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.tts.UtteranceProgressListener
import android.os.Looper
import android.os.Handler
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import sched.engine.Failure
import sched.engine.Input
import sched.engine.Requirement
import sched.engine.Source
import java.util.Locale
import java.util.UUID

/**
 * Speech to text, kept on the phone where it can be. It hands over the words as they are heard, for the listening bar, and one [Input] at the end:
 * the text, or the failure. It never decides what the words mean. Create and use it on the main thread.
 */
class Voice(private val context: Context, private val listener: Listener) : VoiceControl {
    interface Listener {
        fun hearing(words: String)
        /** How loud the voice is now, 0 to 1: the mic's shape follows it. */
        fun level(level: Float) {}
        fun heard(input: Input)
    }

    private var recognizer: SpeechRecognizer? = null

    override fun start(favour: List<String>) {
        cancel()
        if (!available(context)) { listener.heard(fault(Failure.PERMISSION_MISSING, Requirement.SPEECH_PACK)); return }
        // Starting can still fail on some phones (a recognizer that will not bind, a service that throws): that is the one
        // "voice failed" reply, never a crash.
        try { begin(favour) } catch (e: RuntimeException) { cancel(); listener.heard(fault(Failure.VOICE_FAILED)) }
    }

    private fun begin(favour: List<String>) {
        val r = if (strict(context)) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        // Late is dropped (DESIGN.md, Principles): a recognizer replaced or cancelled can still call back; only the current one is heard.
        fun current() = recognizer === r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { if (current()) listener.level(((rmsdB - RMS_QUIET) / (RMS_LOUD - RMS_QUIET)).coerceIn(0f, 1f)) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                if (current()) first(partialResults)?.let { listener.hearing(it) }
            }
            override fun onResults(results: Bundle?) {
                if (!current()) return
                // Every guess, best first: the engine acts on the first unless it means nothing, then tries the others.
                val guesses = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
                finish(
                    if (guesses.isEmpty()) fault(Failure.NOTHING_HEARD)
                    else Input.Text(UUID.randomUUID().toString(), guesses[0], Source.VOICE, alternatives = guesses.drop(1)),
                )
            }
            override fun onError(error: Int) {
                if (!current()) return
                finish(when (error) {
                    // Nothing heard, or the recognizer still busy from a press just before: not the person's doing, so it is
                    // treated as nothing heard (quiet the first time).
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> fault(Failure.NOTHING_HEARD)
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> fault(Failure.PERMISSION_MISSING, Requirement.MICROPHONE)
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                        fault(Failure.PERMISSION_MISSING, Requirement.SPEECH_PACK)
                    else -> fault(Failure.VOICE_FAILED)
                })
            }
        })
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, GUESSES)
            // Lean toward the person's own titles, so their names are heard as themselves (Android 13 on; others ignore it).
            .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && favour.isNotEmpty()) putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(favour)) }
            // Room to pause mid-thought ("Dentist on... Thursday at 3") before a tap-to-talk session ends by itself. Some
            // recognizers ignore these; holding the mic always works.
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, PAUSE_MS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, PAUSE_MS))
    }

    /** Stop listening and use what was heard. */
    override fun stop() { recognizer?.stopListening() }

    /** Stop and drop it: slid away, nothing is said. */
    override fun cancel() {
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
    }

    private fun finish(input: Input) {
        cancel()
        listener.heard(input)
    }

    companion object {
        /**
         * The strict on-device recognizer. Asking for it where it does not exist throws, and many phones lack it even with the
         * offline speech pack installed; there the phone's own recognizer is used instead, asked to stay offline. The app itself
         * still has no internet permission either way.
         */
        fun strict(context: Context) = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        /** Some way to turn speech into text exists on this phone. */
        fun available(context: Context) = strict(context) || SpeechRecognizer.isRecognitionAvailable(context)

        /** How many guesses to ask the recognizer for. */
        private const val GUESSES = 5

        /** The recognizer's loudness, in its own dB scale, from silence to a clear voice. */
        private const val RMS_QUIET = -2f
        private const val RMS_LOUD = 10f
    }

    private fun first(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
    private fun fault(f: Failure, missing: Requirement? = null) = Input.Fault(UUID.randomUUID().toString(), f, missing)
}

/**
 * Speaks the engine's spoken lines. Only answers to spoken input are ever spoken. It says when it has finished ([whenQuiet]),
 * so the mic listening for an answer never hears the question. [whenQuiet] is for the main thread; [say] may come from anywhere.
 */
class Speaker(context: Context) {
    private var ready = false
    private lateinit var tts: TextToSpeech
    private val main = Handler(Looper.getMainLooper())
    private var speaking = false
    private val waiting = ArrayList<() -> Unit>()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                tts.language = Locale.US
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { main.post { quiet() } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { main.post { quiet() } }
                    override fun onError(utteranceId: String?, errorCode: Int) { main.post { quiet() } }
                })
            }
        }
    }

    /** Called from the engine's thread; speaking and waiting live on the main thread, in the order things were said. */
    fun say(line: String) {
        main.post { if (ready) speaking = tts.speak(line, TextToSpeech.QUEUE_FLUSH, null, "sched") == TextToSpeech.SUCCESS }
    }

    fun whenQuiet(then: () -> Unit) { if (speaking) waiting += then else then() }

    /** The person acts (the mic pressed): stop talking at once, so the mic never hears the app; what waited for quiet is let go. */
    fun hush() {
        waiting.clear()
        if (ready && speaking) tts.stop()
        speaking = false
    }

    private fun quiet() {
        speaking = false
        val now = waiting.toList()
        waiting.clear()
        now.forEach { it() }
    }
}

/** How long a pause may be before a tap-to-talk session ends. */
private const val PAUSE_MS = 2_500L
