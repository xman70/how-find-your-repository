package eyeaccess.core.engine.speech

/**
 * Splits text for a speech engine that accepts at most a fixed number of characters at a time
 * (`TextToSpeech.getMaxSpeechInputLength()`), at spaces where possible (ADR-041).
 */
object SpeechChunks {

    fun split(text: String, maxLength: Int): List<String> {
        require(maxLength > 0) { "maxLength must be positive" }
        val chunks = mutableListOf<String>()
        var rest = text.trim()
        while (rest.isNotEmpty()) {
            if (rest.length <= maxLength) {
                chunks += rest
                break
            }
            val space = rest.lastIndexOf(' ', maxLength)
            val cut = if (space > 0) space else maxLength
            chunks += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
        }
        return chunks.filter { it.isNotEmpty() }
    }
}
