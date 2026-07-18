package dev.babelfish.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import dev.babelfish.app.asr.StreamingAsr
import dev.babelfish.app.asr.VoskStreamingAsr
import dev.babelfish.app.databinding.ActivityMainBinding
import dev.babelfish.app.model.Language
import dev.babelfish.app.speech.SpeechOutput
import dev.babelfish.app.stream.StablePrefixCommitter
import dev.babelfish.app.translation.MlKitTranslationEngine
import dev.babelfish.app.translation.TranslationEngine

class MainActivity : AppCompatActivity(), StreamingAsr.Listener {
    private lateinit var binding: ActivityMainBinding
    private lateinit var asr: StreamingAsr
    private lateinit var speechOutput: SpeechOutput
    private val translator: TranslationEngine = MlKitTranslationEngine()
    private val committer = StablePrefixCommitter()
    private val translationQueue = ArrayDeque<String>()
    private var translationBusy = false
    private var listening = false
    private var sourceLanguage = Language.ENGLISH
    private var targetLanguage = Language.GERMAN
    private val committedSource = StringBuilder()
    private val committedTranslation = StringBuilder()

    private val audioPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) beginListening() else setStatus("Microphone permission is required")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        asr = VoskStreamingAsr(this)
        speechOutput = SpeechOutput(this, ::setStatus)
        configureLanguageMenus()
        configureActions()
    }

    private fun configureLanguageMenus() {
        val labels = Language.entries.map(Language::displayName)
        val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, labels)
        binding.sourceLanguage.setAdapter(adapter)
        binding.targetLanguage.setAdapter(adapter)
        binding.sourceLanguage.setText(sourceLanguage.displayName, false)
        binding.targetLanguage.setText(targetLanguage.displayName, false)

        binding.sourceLanguage.setOnItemClickListener { _, _, position, _ ->
            sourceLanguage = Language.entries[position]
            keepLanguagesDistinct(changedSource = true)
        }
        binding.targetLanguage.setOnItemClickListener { _, _, position, _ ->
            targetLanguage = Language.entries[position]
            keepLanguagesDistinct(changedSource = false)
        }
    }

    private fun configureActions() {
        binding.swapButton.setOnClickListener {
            val oldSource = sourceLanguage
            sourceLanguage = targetLanguage
            targetLanguage = oldSource
            refreshLanguageLabels()
            restartSessionIfActive()
        }
        binding.listenButton.setOnClickListener {
            if (listening) endListening() else ensurePermissionAndStart()
        }
    }

    private fun ensurePermissionAndStart() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            beginListening()
        } else {
            audioPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun beginListening() {
        listening = true
        committer.reset()
        translationQueue.clear()
        translationBusy = false
        committedSource.clear()
        committedTranslation.clear()
        binding.sourceText.text = getString(R.string.waiting_for_speech)
        binding.translatedText.text = getString(R.string.empty_translation)
        binding.listenButton.setText(R.string.stop_listening)
        setStatus("Preparing offline translation model...")
        val source = sourceLanguage
        val target = targetLanguage
        translator.prepare(source, target) { result ->
            runOnUiThread {
                if (!listening || source != sourceLanguage || target != targetLanguage) {
                    return@runOnUiThread
                }
                result.onSuccess {
                    setStatus("Preparing ${source.displayName} speech model...")
                    asr.start(source, this)
                }.onFailure {
                    endListening()
                    setStatus("Translation model failed: ${it.message ?: "unknown error"}")
                }
            }
        }
    }

    private fun endListening() {
        listening = false
        asr.stop()
        speechOutput.stop()
        translationQueue.clear()
        translationBusy = false
        binding.listenButton.setText(R.string.start_listening)
        setStatus(getString(R.string.tap_to_begin))
    }

    override fun onReady() = runOnUiThread {
        setStatus("Listening in ${sourceLanguage.displayName}")
    }

    override fun onPartial(text: String) = runOnUiThread {
        binding.sourceText.text = joined(committedSource, text)
        committer.acceptPartial(text)?.let(::translateChunk)
    }

    override fun onFinal(text: String) = runOnUiThread {
        binding.sourceText.text = joined(committedSource, text)
        committer.acceptFinal(text)?.let(::translateChunk)
        appendChunk(committedSource, text)
        binding.sourceText.text = committedSource.toString()
    }

    override fun onRecoverableError(message: String) = runOnUiThread { setStatus(message) }

    override fun onFatalError(message: String) = runOnUiThread {
        endListening()
        setStatus(message)
    }

    private fun translateChunk(chunk: String) {
        translationQueue.addLast(chunk)
        translateNextChunk()
    }

    private fun translateNextChunk() {
        if (translationBusy || translationQueue.isEmpty() || !listening) return
        translationBusy = true
        val chunk = translationQueue.removeFirst()
        val target = targetLanguage
        translator.translate(chunk) { result ->
            runOnUiThread {
                translationBusy = false
                if (!listening || target != targetLanguage) return@runOnUiThread
                result.onSuccess { translated ->
                    appendChunk(committedTranslation, translated)
                    binding.translatedText.text = committedTranslation.toString()
                    speechOutput.speak(translated, target)
                }.onFailure {
                    setStatus("Translation failed: ${it.message ?: "unknown error"}")
                }
                translateNextChunk()
            }
        }
    }

    private fun keepLanguagesDistinct(changedSource: Boolean) {
        if (sourceLanguage == targetLanguage) {
            if (changedSource) {
                targetLanguage = Language.entries.first { it != sourceLanguage }
            } else {
                sourceLanguage = Language.entries.first { it != targetLanguage }
            }
        }
        refreshLanguageLabels()
        restartSessionIfActive()
    }

    private fun refreshLanguageLabels() {
        binding.sourceLanguage.setText(sourceLanguage.displayName, false)
        binding.targetLanguage.setText(targetLanguage.displayName, false)
    }

    private fun restartSessionIfActive() {
        if (!listening) return
        asr.stop()
        beginListening()
    }

    private fun joined(prefix: StringBuilder, suffix: String): String =
        listOf(prefix.toString(), suffix).filter(String::isNotBlank).joinToString(" ")

    private fun appendChunk(builder: StringBuilder, chunk: String) {
        if (chunk.isBlank()) return
        if (builder.isNotEmpty()) builder.append(' ')
        builder.append(chunk.trim())
    }

    private fun setStatus(message: String) {
        binding.statusText.text = message
    }

    override fun onDestroy() {
        asr.destroy()
        speechOutput.destroy()
        translator.close()
        super.onDestroy()
    }
}
