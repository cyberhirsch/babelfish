package dev.babelfish.app.asr

import android.content.Context
import dev.babelfish.app.model.Language
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ExecutorService
import java.util.zip.ZipInputStream

class VoskModelPackManager(
    context: Context,
    private val executor: ExecutorService,
) {
    data class Pack(val directoryName: String, val url: String)

    private val modelsDirectory = File(context.filesDir, "models")
    private val packs = mapOf(
        Language.ENGLISH to Pack(
            "vosk-model-small-en-us-0.15",
            "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
        ),
        Language.GERMAN to Pack(
            "vosk-model-small-de-0.15",
            "https://alphacephei.com/vosk/models/vosk-model-small-de-0.15.zip",
        ),
        Language.TURKISH to Pack(
            "vosk-model-small-tr-0.3",
            "https://alphacephei.com/vosk/models/vosk-model-small-tr-0.3.zip",
        ),
    )

    fun prepare(
        language: Language,
        progress: (String) -> Unit,
        complete: (Result<File>) -> Unit,
    ) {
        val pack = requireNotNull(packs[language])
        val destination = File(modelsDirectory, pack.directoryName)
        if (VoskModelLayout.isComplete(destination)) {
            executor.execute { complete(Result.success(destination)) }
            return
        }

        executor.execute {
            complete(runCatching {
                progress("Downloading ${language.displayName} speech pack once...")
                downloadAndExtract(pack, destination, progress)
                check(VoskModelLayout.isComplete(destination)) { "The downloaded model pack is incomplete" }
                destination
            })
        }
    }

    private fun downloadAndExtract(pack: Pack, destination: File, progress: (String) -> Unit) {
        modelsDirectory.mkdirs()
        destination.deleteRecursively()

        val connection = URL(pack.url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.connect()
        check(connection.responseCode in 200..299) { "Model download failed (${connection.responseCode})" }

        val total = connection.contentLengthLong.coerceAtLeast(1L)
        var read = 0L
        var reportedPercent = -1
        ZipInputStream(connection.inputStream.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val output = safeOutputFile(modelsDirectory, entry.name)
                if (entry.isDirectory) {
                    output.mkdirs()
                } else {
                    output.parentFile?.mkdirs()
                    output.outputStream().buffered().use { stream ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            stream.write(buffer, 0, count)
                            read += count
                            val percent = ((read * 100) / total).toInt().coerceAtMost(99)
                            if (percent / 10 != reportedPercent / 10) {
                                reportedPercent = percent
                                progress("Installing speech pack: $percent%")
                            }
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        connection.disconnect()
    }

    private fun safeOutputFile(root: File, entryName: String): File {
        val output = File(root, entryName)
        val rootPath = root.canonicalPath + File.separator
        check(output.canonicalPath.startsWith(rootPath)) { "Unsafe model archive entry" }
        return output
    }

}

internal object VoskModelLayout {
    fun isComplete(directory: File): Boolean {
        val modernLayout =
            File(directory, "am/final.mdl").isFile &&
                File(directory, "conf/model.conf").isFile
        val legacyLayout =
            File(directory, "final.mdl").isFile &&
                File(directory, "mfcc.conf").isFile &&
                File(directory, "HCLr.fst").isFile &&
                File(directory, "Gr.fst").isFile
        return modernLayout || legacyLayout
    }
}
