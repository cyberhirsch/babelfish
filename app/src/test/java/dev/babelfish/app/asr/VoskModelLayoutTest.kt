package dev.babelfish.app.asr

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VoskModelLayoutTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun acceptsModernEnglishAndGermanLayout() {
        val model = temporaryFolder.newFolder("modern")
        model.resolve("am").mkdirs()
        model.resolve("am/final.mdl").createNewFile()
        model.resolve("conf").mkdirs()
        model.resolve("conf/model.conf").createNewFile()

        assertTrue(VoskModelLayout.isComplete(model))
    }

    @Test
    fun acceptsLegacyTurkishLayout() {
        val model = temporaryFolder.newFolder("turkish")
        listOf("final.mdl", "mfcc.conf", "HCLr.fst", "Gr.fst").forEach {
            model.resolve(it).createNewFile()
        }

        assertTrue(VoskModelLayout.isComplete(model))
    }

    @Test
    fun rejectsPartialDownload() {
        val model = temporaryFolder.newFolder("partial")
        model.resolve("final.mdl").createNewFile()

        assertFalse(VoskModelLayout.isComplete(model))
    }
}
