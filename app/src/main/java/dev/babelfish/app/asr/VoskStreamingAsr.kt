package dev.babelfish.app.asr

import android.content.Context
import dev.babelfish.app.model.Language
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class VoskStreamingAsr(context: Context) : StreamingAsr, RecognitionListener {
    private val executor = Executors.newSingleThreadExecutor()
    private val packs = VoskModelPackManager(context.applicationContext, executor)
    private val generation = AtomicInteger()
    private val lifecycleLock = Any()
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var speechService: SpeechService? = null
    private var listener: StreamingAsr.Listener? = null

    override fun start(language: Language, listener: StreamingAsr.Listener) {
        stop()
        this.listener = listener
        val requestGeneration = generation.incrementAndGet()
        packs.prepare(
            language = language,
            progress = listener::onRecoverableError,
        ) { result ->
            if (generation.get() != requestGeneration) return@prepare
            result.onSuccess { directory ->
                runCatching {
                    val loadedModel = Model(directory.absolutePath)
                    val loadedRecognizer = Recognizer(loadedModel, SAMPLE_RATE).apply {
                        setWords(true)
                        setPartialWords(true)
                    }
                    val started = synchronized(lifecycleLock) {
                        if (generation.get() != requestGeneration) {
                            loadedRecognizer.close()
                            loadedModel.close()
                            false
                        } else {
                            model = loadedModel
                            recognizer = loadedRecognizer
                            speechService = SpeechService(loadedRecognizer, SAMPLE_RATE).also {
                                it.startListening(this)
                            }
                            true
                        }
                    }
                    if (started) listener.onReady()
                }.onFailure {
                    if (generation.get() == requestGeneration) {
                        listener.onFatalError(it.message ?: "Unable to load speech model")
                    }
                }
            }.onFailure {
                if (generation.get() == requestGeneration) {
                    listener.onFatalError(it.message ?: "Unable to install speech model")
                }
            }
        }
    }

    override fun stop() {
        generation.incrementAndGet()
        synchronized(lifecycleLock) {
            speechService?.stop()
            speechService?.shutdown()
            speechService = null
            recognizer?.close()
            recognizer = null
            model?.close()
            model = null
        }
    }

    override fun destroy() {
        stop()
        listener = null
        executor.shutdownNow()
    }

    override fun onPartialResult(hypothesis: String?) {
        extract(hypothesis, "partial")?.let { listener?.onPartial(it) }
    }

    override fun onResult(hypothesis: String?) {
        extract(hypothesis, "text")?.let { listener?.onFinal(it) }
    }

    override fun onFinalResult(hypothesis: String?) {
        extract(hypothesis, "text")?.let { listener?.onFinal(it) }
    }

    override fun onError(exception: Exception?) {
        listener?.onFatalError(exception?.message ?: "Speech recognition failed")
    }

    override fun onTimeout() {
        listener?.onRecoverableError("Listening")
    }

    private fun extract(json: String?, key: String): String? =
        json?.let { JSONObject(it).optString(key).trim() }?.takeIf(String::isNotEmpty)

    private companion object {
        const val SAMPLE_RATE = 16_000.0f
    }
}
