package dev.babelfish.app.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StablePrefixCommitterTest {
    @Test
    fun commitsOnlyConfirmedPrefix() {
        val committer = StablePrefixCommitter(confirmationsRequired = 3)

        assertNull(committer.acceptPartial("good"))
        assertNull(committer.acceptPartial("good morning"))
        assertEquals("good", committer.acceptPartial("good morning everyone"))
        assertEquals("morning everyone", committer.acceptFinal("good morning everyone"))
    }

    @Test
    fun finalResultFlushesAndResets() {
        val committer = StablePrefixCommitter(confirmationsRequired = 2)

        committer.acceptPartial("hello world")
        assertEquals("hello world", committer.acceptFinal("hello world"))
        assertEquals("new phrase", committer.acceptFinal("new phrase"))
    }
}
