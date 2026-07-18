package dev.babelfish.app.translation

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import dev.babelfish.app.model.Language

class MlKitTranslationEngine : TranslationEngine {
    private var translator: Translator? = null
    private var generation = 0

    override fun prepare(
        source: Language,
        target: Language,
        complete: (Result<Unit>) -> Unit,
    ) {
        generation++
        val requestGeneration = generation
        translator?.close()

        val client = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(source.mlKitCode())
                .setTargetLanguage(target.mlKitCode())
                .build(),
        )
        translator = client
        client.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                if (generation == requestGeneration) complete(Result.success(Unit))
            }
            .addOnFailureListener { error ->
                if (generation == requestGeneration) complete(Result.failure(error))
            }
    }

    override fun translate(text: String, complete: (Result<String>) -> Unit) {
        val client = translator
        if (client == null) {
            complete(Result.failure(IllegalStateException("Translation model is not ready")))
            return
        }
        val requestGeneration = generation
        client.translate(text)
            .addOnSuccessListener { translated ->
                if (generation == requestGeneration) complete(Result.success(translated))
            }
            .addOnFailureListener { error ->
                if (generation == requestGeneration) complete(Result.failure(error))
            }
    }

    override fun close() {
        generation++
        translator?.close()
        translator = null
    }

    private fun Language.mlKitCode(): String = when (this) {
        Language.ENGLISH -> TranslateLanguage.ENGLISH
        Language.GERMAN -> TranslateLanguage.GERMAN
        Language.TURKISH -> TranslateLanguage.TURKISH
    }
}
