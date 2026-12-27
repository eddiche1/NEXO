package com.nexo.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

/** NEXO's voice (Android text-to-speech, Arabic). All calls must come from the main thread. */
class Speaker(ctx: Context) {
    private var tts: TextToSpeech? = null
    private val ready = CompletableDeferred<Boolean>()

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                try {
                    tts?.setLanguage(Locale("ar"))
                    tts?.setSpeechRate(0.95f)
                } catch (e: Exception) {
                }
                ready.complete(true)
            } else {
                ready.complete(false)
            }
        }
    }

    suspend fun say(text: String) {
        NexoState.reply.value = text
        val ok = withTimeoutOrNull(4000) { ready.await() } ?: false
        val t = tts
        if (!ok || t == null) return
        withTimeoutOrNull(20000) {
            suspendCancellableCoroutine<Unit> { cont ->
                val id = UUID.randomUUID().toString()
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == id && cont.isActive) cont.resume(Unit)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == id && cont.isActive) cont.resume(Unit)
                    }
                })
                val r = t.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
                if (r != TextToSpeech.SUCCESS && cont.isActive) cont.resume(Unit)
                cont.invokeOnCancellation { Handler(Looper.getMainLooper()).post { t.stop() } }
            }
        }
    }

    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}

/** Listens once through Android's speech recognizer (Moroccan Arabic, offline when there is no internet). */
class Listener(private val ctx: Context) {

    private var current: SpeechRecognizer? = null
    private val main = Handler(Looper.getMainLooper())

    /** Make the listen() currently running return null (used when another trigger arrives). */
    fun cancelCurrent() {
        main.post {
            try {
                current?.cancel()
                current?.destroy()
            } catch (e: Exception) {
            }
            current = null
        }
    }

    suspend fun listen(timeoutMs: Long = 9000): List<String>? {
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            NexoState.status.value = "التعرف على الصوت ما كاينش فهاد الهاتف"
            return null
        }
        var r = once("ar-MA", timeoutMs)
        if (r.error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || r.error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
            r = once("ar", timeoutMs)
        }
        return r.alts
    }

    private class Heard(val alts: List<String>?, val error: Int)

    private suspend fun once(lang: String, timeoutMs: Long): Heard {
        val offline = !Actions.isOnline(ctx)
        return withTimeoutOrNull(timeoutMs + 4000) {
            suspendCancellableCoroutine<Heard> { cont ->
                val sr = SpeechRecognizer.createSpeechRecognizer(ctx)
                current = sr
                sr.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        NexoState.status.value = "كنسمعك..."
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}

                    override fun onPartialResults(partialResults: Bundle?) {
                        val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!p.isNullOrEmpty()) NexoState.heard.value = p[0]
                    }

                    override fun onResults(results: Bundle?) {
                        val l = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!l.isNullOrEmpty()) NexoState.heard.value = l[0]
                        finish(sr, Heard(l?.toList(), 0), cont)
                    }

                    override fun onError(error: Int) {
                        finish(sr, Heard(null, error), cont)
                    }
                })
                val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline)
                    .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
                try {
                    sr.startListening(i)
                } catch (e: Exception) {
                    finish(sr, Heard(null, -1), cont)
                }
                cont.invokeOnCancellation {
                    main.post {
                        try {
                            sr.cancel()
                            sr.destroy()
                        } catch (e: Exception) {
                        }
                        if (current === sr) current = null
                    }
                }
            }
        } ?: Heard(null, SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
    }

    private fun finish(sr: SpeechRecognizer, r: Heard, cont: kotlinx.coroutines.CancellableContinuation<Heard>) {
        try {
            sr.destroy()
        } catch (e: Exception) {
        }
        if (current === sr) current = null
        if (cont.isActive) cont.resume(r)
    }
}
