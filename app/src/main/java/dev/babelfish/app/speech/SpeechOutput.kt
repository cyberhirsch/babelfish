package dev.babelfish.app.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import dev.babelfish.app.model.Language
import java.util.UUID

class SpeechOutput(context: Context, private val onStatus: (String) -> Unit) :
    TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context.applicationContext, this)
    private var ready = false

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (!ready) onStatus("Offline speech output is unavailable")
    }

    fun speak(text: String, language: Language) {
        if (!ready || text.isBlank()) return
        val support = tts.setLanguage(language.locale)
        if (support < TextToSpeech.LANG_AVAILABLE) {
            onStatus("Install the ${language.displayName} offline voice in Android settings")
            return
        }
        tts.speak(text, TextToSpeech.QUEUE_ADD, null, UUID.randomUUID().toString())
    }

    fun stop() = tts.stop()

    fun destroy() {
        tts.stop()
        tts.shutdown()
    }
}

