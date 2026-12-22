package dev.pelotasplus.ugh.data

/** Unpacks the PKLITE-packed ugh.exe to its program image (no MZ header). */
internal object Pklite {
    private const val START = 0x330
    private const val MAX_SIZE = 1 shl 20
    private const val ESCAPE = 25

    // Code value -> length, for the three stages of the length code.
    private val LEN1 = mapOf(0 to 4, 2 to 5, 3 to 6, 4 to 7, 10 to 8, 11 to 9, 12 to 10)
    private val LEN2 = mapOf(2 to 11, 3 to 12, 4 to ESCAPE, 10 to 13, 11 to 14, 12 to 15)
    private val LEN3 = mapOf(2 to 16, 3 to 17, 4 to 18, 10 to 19, 11 to 20, 12 to 21, 13 to 22, 14 to 23, 15 to 24)

    // Code value -> high byte of the distance.
    private val HIGH = mapOf(
        0 to 1, 1 to 2, 4 to 3, 5 to 4, 6 to 5, 7 to 6,
        16 to 7, 17 to 8, 18 to 9, 19 to 10, 20 to 11, 21 to 12, 22 to 13,
    )

    fun isPacked(file: ByteArray): Boolean = file.size > START && Bytes(file).ascii(0x1E, 6) == "PKLITE"

    fun unpack(file: ByteArray): ByteArray = Stream(Bytes(file)).unpack()

    private fun damaged(): Nothing = throw ImportException("The file is damaged: it does not unpack.")

    private class Stream(private val src: Bytes) {
        private var at = START
        private var bits = word()
        private var left = 16

        private fun byte(): Int = src.u8(at++)
        private fun word(): Int = byte() or (byte() shl 8)

        /** Lowest bit first. The next word is fetched as soon as the 16th bit is used. */
        private fun bit(): Int {
            val b = bits and 1
            bits = bits shr 1
            if (--left == 0) {
                bits = word()
                left = 16
            }
            return b
        }

        private fun length(): Int {
            var v = (bit() shl 1) or bit()
            if (v >= 2) return v
            v = (v shl 1) or bit()
            if (v == 0) return LEN1.getValue(0)
            v = (v shl 1) or bit()
            if (v < 5) return LEN1[v] ?: damaged()
            v = (v shl 1) or bit()
            if (v <= 12) return LEN1[v] ?: damaged()
            v = nextStage(v)
            if (v <= 12) return LEN2[v] ?: damaged()
            return LEN3[nextStage(v)] ?: damaged()
        }

        private fun nextStage(previous: Int): Int {
            val v = (previous and 3 shl 1) or bit()
            return if (v >= 5) (v shl 1) or bit() else v
        }

        private fun distanceHigh(length: Int): Int {
            if (length == 2 || bit() == 1) return 0
            var v = 0
            repeat(3) { v = (v shl 1) or bit() }
            if (v >= 2) {
                v = (v shl 1) or bit()
                if (v >= 8) {
                    v = (v shl 1) or bit()
                    if (v >= 0x17) return ((v shl 1) or bit()) and 0xDF
                }
            }
            return HIGH[v] ?: damaged()
        }

        fun unpack(): ByteArray {
            val out = ByteArray(MAX_SIZE)
            var n = 0
            while (true) {
                if (bit() == 0) {
                    if (n == MAX_SIZE) damaged()
                    out[n++] = byte().toByte()
                    continue
                }
                var length = length()
                if (length == ESCAPE) {
                    val e = byte()
                    if (e == 0xFF) return out.copyOf(n)
                    if (e == 0xFE) continue
                    length += e
                }
                val distance = (distanceHigh(length) shl 8) or byte()
                if (distance !in 1..n || n + length > MAX_SIZE) damaged()
                repeat(length) {
                    out[n] = out[n - distance]
                    n++
                }
            }
        }
    }
}
