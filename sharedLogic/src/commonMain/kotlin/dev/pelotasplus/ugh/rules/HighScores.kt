package dev.pelotasplus.ugh.rules

import dev.pelotasplus.ugh.data.HighScore

/** The best five, best first. */
class HighScores(val entries: List<HighScore>) {
    /** Where [score] would go, or null. It goes above its equals. */
    fun rank(score: Int): Int? = entries.indexOfFirst { score >= it.score }.takeIf { it >= 0 }

    fun with(name: String, score: Int): HighScores {
        val rank = rank(score) ?: return this
        val entry = HighScore(name.ifEmpty { NOBODY }, score)
        return HighScores((entries.take(rank) + entry + entries.drop(rank)).take(entries.size))
    }

    /** A line each: score, space, name. */
    fun toText(): String = entries.joinToString("\n") { "${it.score} ${it.name}" }

    companion object {
        const val NAME_LENGTH = 12
        private const val NOBODY = "INCOGNITUS"

        fun isAllowed(c: Char) = c in 'A'..'Z' || c in '0'..'9' || c == ' '

        /** What [toText] wrote, or null if it is damaged. */
        fun parse(text: String, size: Int): HighScores? {
            val entries = text.lines().map { line ->
                val score = line.substringBefore(' ').toIntOrNull()?.takeIf { it in 0..999_999 } ?: return null
                val name = line.substringAfter(' ', "").takeIf { it.length <= NAME_LENGTH && it.all(::isAllowed) } ?: return null
                HighScore(name, score)
            }
            return HighScores(entries).takeIf { entries.size == size && entries == entries.sortedByDescending { it.score } }
        }
    }
}
