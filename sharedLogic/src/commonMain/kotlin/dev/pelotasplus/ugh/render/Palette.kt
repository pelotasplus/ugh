package dev.pelotasplus.ugh.render

/**
 * 256 colours. [rgb6] holds 128 or 256 triples of 6 bits. 128 repeat, since bit
 * 7 of a pixel means "solid", but the original stops at [LAST_REPEATED]: some
 * rock turns black under water.
 */
class Palette(val rgb6: ByteArray) {
    private val colors = IntArray(256) { i ->
        if (rgb6.size == HALF && i > LAST_REPEATED) return@IntArray 0xFF shl 24
        val p = i * 3 % rgb6.size
        fun c(k: Int): Int = rgb6[p + k].toInt().let { (it shl 2) or (it shr 4) }
        (0xFF shl 24) or (c(0) shl 16) or (c(1) shl 8) or c(2)
    }

    fun argb(index: Int): Int = colors[index]

    /** For fades; [brightness] 0..256. */
    fun dimmed(brightness: Int): Palette =
        if (brightness >= 256) this else Palette(ByteArray(rgb6.size) { (rgb6[it] * maxOf(brightness, 0) shr 8).toByte() })

    private companion object {
        const val HALF = 128 * 3
        const val LAST_REPEATED = 0xD8
    }
}
