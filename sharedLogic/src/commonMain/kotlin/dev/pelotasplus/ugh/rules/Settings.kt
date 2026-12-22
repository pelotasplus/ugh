package dev.pelotasplus.ugh.rules

/** The original's three, and an easier one: it takes a hit a quarter harder to crash, and fuel lasts twice as long. */
enum class Difficulty(internal val original: Int) { SUPER_EASY(0), EASY(0), MEDIUM(1), HARD(2) }

/** What the menu remembers. [reached] is the furthest level (from 0) of the one player's game and of the team's. */
data class Settings(
    val difficulty: Difficulty = Difficulty.EASY,
    val players: Int = 1,
    val reached: List<Int> = listOf(0, 0),
) {
    fun reaching(level: Int) = copy(reached = reached.mapIndexed { i, r -> if (i == players - 1) maxOf(r, level) else r })

    fun toText(): String = "$difficulty $players ${reached.joinToString(" ")}"

    companion object {
        /** What [toText] wrote, or null if it is damaged. */
        fun parse(text: String): Settings? {
            val words = text.trim().split(' ')
            val numbers = words.drop(1).map { it.toIntOrNull() ?: return null }
            if (numbers.size != 3 || numbers[0] !in 1..2 || numbers.any { it < 0 }) return null
            val difficulty = Difficulty.entries.find { it.name == words[0] } ?: return null
            return Settings(difficulty, numbers[0], numbers.drop(1))
        }
    }
}
