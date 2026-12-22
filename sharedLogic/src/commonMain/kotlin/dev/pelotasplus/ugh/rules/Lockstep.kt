package dev.pelotasplus.ugh.rules

/**
 * Two phones play the same game by exchanging only what is pressed. [me] is this phone's player, 0 or 1. A press
 * counts [delay] steps later on both (the same number, at least 1), so that it can get there in time; if it does not, the game waits.
 *
 * A [message] repeats what the other has not confirmed. So it does not matter which ones get lost, or arrive twice.
 */
class Lockstep(val me: Int, delay: Int = 4) {
    init {
        require(delay >= 1) { "Both would wait for the other's first step" }
    }

    private val own = MutableList<Byte>(delay) { 0 }
    private val other = MutableList<Byte>(delay) { 0 }
    private var confirmed = delay // of our own

    /** Steps played. */
    var steps = 0
        private set

    /** Steps of the other that are here and not played. */
    val spare get() = other.size - steps

    /** The next step for the game, or null while the other's part is missing. Asks for [pressed] only in the first case. */
    fun step(pressed: () -> Input): Input? {
        if (spare <= 0) return null
        own += pressed().toByte()
        val both = listOf(own[steps], other[steps]).map { it.toInt() }
        steps++
        return Input(
            keys = (if (me == 0) both else both.reversed()).map(::keys),
            anyKey = both.any { it and ANY_KEY != 0 },
            pause = both.any { it and PAUSE != 0 },
            quit = both.any { it and QUIT != 0 },
        )
    }

    fun message(): ByteArray =
        byteArrayOf(KIND) + other.size.toBytes() + confirmed.toBytes() + own.subList(confirmed, own.size).toByteArray()

    /** Ignores what it cannot use. */
    fun receive(message: ByteArray) {
        if (message.size < HEADER || message[0] != KIND) return
        val confirms = message.int(1)
        val first = message.int(5)
        if (confirms !in 0..own.size || first !in 0..other.size) return
        confirmed = maxOf(confirmed, confirms)
        for (i in HEADER + other.size - first until message.size) other += message[i]
    }

    companion object {
        const val KIND = 'K'.code.toByte()
        private const val HEADER = 9
        private const val ANY_KEY = 32
        private const val PAUSE = 64
        private const val QUIT = 128

        private fun Input.toByte(): Byte {
            val k = keys.firstOrNull() ?: Keys.NONE
            return listOf(k.up, k.down, k.left, k.right, k.fire, anyKey, pause, quit)
                .foldIndexed(0) { i, bits, on -> if (on) bits or (1 shl i) else bits }.toByte()
        }

        private fun keys(bits: Int) = Keys(bits and 1 != 0, bits and 2 != 0, bits and 4 != 0, bits and 8 != 0, bits and 16 != 0)
    }
}

internal fun Int.toBytes() = ByteArray(4) { (this shr 24 - 8 * it).toByte() }

internal fun ByteArray.int(at: Int) = (0..3).fold(0) { v, i -> v shl 8 or (this[at + i].toInt() and 0xFF) }
