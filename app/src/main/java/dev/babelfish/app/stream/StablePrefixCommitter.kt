package dev.babelfish.app.stream

class StablePrefixCommitter(private val confirmationsRequired: Int = 3) {
    private var previousTokens = emptyList<String>()
    private var stability = emptyList<Int>()
    private var committedCount = 0

    fun acceptPartial(text: String): String? {
        val tokens = tokenize(text)
        stability = tokens.indices.map { index ->
            if (previousTokens.getOrNull(index).equals(tokens[index], ignoreCase = true)) {
                stability.getOrElse(index) { 0 } + 1
            } else {
                1
            }
        }
        previousTokens = tokens

        var stableCount = committedCount
        while (stableCount < tokens.size && stability[stableCount] >= confirmationsRequired) {
            stableCount++
        }
        if (stableCount == committedCount) return null

        val chunk = tokens.subList(committedCount, stableCount).joinToString(" ")
        committedCount = stableCount
        return chunk
    }

    fun acceptFinal(text: String): String? {
        val tokens = tokenize(text)
        val chunk = if (committedCount < tokens.size) {
            tokens.subList(committedCount, tokens.size).joinToString(" ")
        } else {
            null
        }
        reset()
        return chunk
    }

    fun reset() {
        previousTokens = emptyList()
        stability = emptyList()
        committedCount = 0
    }

    private fun tokenize(text: String): List<String> =
        text.trim().split(Regex("\\s+")).filter(String::isNotBlank)
}

