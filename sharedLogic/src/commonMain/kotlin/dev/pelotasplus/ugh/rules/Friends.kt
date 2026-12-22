package dev.pelotasplus.ugh.rules

/** A game on two phones, the same on both: [level] from 0, and a [seed] for the rain. */
class Together(val level: Int, val difficulty: Difficulty, val seed: Int)

/** What the one who searches would like to play. */
class Wish(val level: Int, val difficulty: Difficulty)

/** Finds one other phone and talks to it. Everything happens on the game's thread. */
interface Friends {
    val state: State

    /** Gets what the other phone [send]s. */
    var onMessage: (ByteArray) -> Unit

    /** Starts anew, whatever went on before. */
    fun search(wish: Wish)

    /** To [Asks]. */
    fun answer(yes: Boolean)
    fun stop()

    /** Messages may get lost when the connection breaks. It is found again without a word. */
    fun send(message: ByteArray)

    sealed interface State

    /** Nobody yet, perhaps because of a [problem]. */
    class Looks(val problem: String? = null) : State
    class Asks(val name: String) : State

    /** We said yes, [name] has not yet. */
    class Waits(val name: String) : State

    /** Both said yes. [me] is this phone's player, 0 or 1. [delay] is for [Lockstep]. */
    class Plays(val name: String, val me: Int, val together: Together, val delay: Int) : State
}

/** [text] in lines for the game's letters, which are only capitals, digits and some signs. */
fun rockLines(text: String, width: Int = 20): List<String> = text.lines().flatMap { line ->
    val words = line.uppercase().map { if (it in ' '..'Z') it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }
    words.fold(listOf<String>()) { lines, word ->
        val longer = lines.lastOrNull()?.let { "$it $word" }
        if (longer != null && longer.length <= width) lines.dropLast(1) + longer else lines + word.chunked(width)
    }
}
