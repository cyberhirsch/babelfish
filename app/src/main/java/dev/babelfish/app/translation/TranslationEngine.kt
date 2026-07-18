package dev.babelfish.app.translation

import dev.babelfish.app.model.Language

interface TranslationEngine {
    fun prepare(source: Language, target: Language, complete: (Result<Unit>) -> Unit)
    fun translate(text: String, complete: (Result<String>) -> Unit)
    fun close()
}
