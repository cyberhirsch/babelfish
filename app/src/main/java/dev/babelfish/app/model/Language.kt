package dev.babelfish.app.model

import java.util.Locale

enum class Language(
    val displayName: String,
    val recognitionTag: String,
    val locale: Locale,
) {
    ENGLISH("English", "en-US", Locale.US),
    GERMAN("German", "de-DE", Locale.GERMANY),
    TURKISH("Turkish", "tr-TR", Locale.forLanguageTag("tr-TR")),
}
