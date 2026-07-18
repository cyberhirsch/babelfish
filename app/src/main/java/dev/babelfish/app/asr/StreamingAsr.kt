package dev.babelfish.app.asr

import dev.babelfish.app.model.Language

interface StreamingAsr {
    interface Listener {
        fun onReady()
        fun onPartial(text: String)
        fun onFinal(text: String)
        fun onRecoverableError(message: String)
        fun onFatalError(message: String)
    }

    fun start(language: Language, listener: Listener)
    fun stop()
    fun destroy()
}

