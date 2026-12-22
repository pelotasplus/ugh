package dev.pelotasplus.ugh.data

/** Pack-Ice 2.31 ("ICE!"): decodes backwards from the last packed byte. */
internal object PackIce {
    fun decode(src: Bytes): ByteArray {
        if (src.ascii(0, 4) != "ICE!") throw ImportException("A picture is missing.")
        return Stream(src, packed = src.be32(4), size = src.be32(8)).decode()
    }

    private class Stream(private val src: Bytes, packed: Int, private val size: Int) {
        private var pos = packed - 1
        private var bits = 0 // left-aligned
        private var left = 8

        init {
            // The lowest set bit of the last byte is only an end marker.
            val first = byte()
            val marker = first.countTrailingZeroBits() + 1
            left = 8 - marker
            bits = (first shr marker shl marker) shl 24
        }

        private fun byte(): Int = src.u8(pos--)

        private fun bits(n: Int): Int {
            while (n > left) {
                bits = bits or (byte() shl (24 - left))
                left += 8
            }
            val v = bits ushr (32 - n)
            bits = bits shl n
            left -= n
            return v
        }

        private fun literals(): Int {
            var n = bits(1)
            if (n == 1) n = bits(1) + 1
            if (n == 2) n = bits(2) + 2
            if (n == 5) n = bits(2) + 5
            if (n == 8) n = bits(3) + 8
            if (n == 15) n = bits(8) + 15
            if (n == 270) n = bits(15) + 270
            return n
        }

        private fun copyLength(): Int = when {
            bits(1) == 0 -> 2
            bits(1) == 0 -> 3
            bits(1) == 0 -> 4 + bits(1)
            bits(1) == 0 -> 6 + bits(2)
            else -> 10 + bits(10)
        }

        private fun distance(length: Int): Int = when {
            length == 2 -> if (bits(1) == 0) 1 + bits(6) else 65 + bits(9)
            bits(1) == 0 -> 33 + bits(8)
            bits(1) == 0 -> 1 + bits(5)
            else -> 289 + bits(12)
        }

        fun decode(): ByteArray {
            val out = ByteArray(size)
            var op = size
            while (true) {
                repeat(literals()) { out[--op] = byte().toByte() }
                if (op == 0) return out
                val length = copyLength()
                var from = distance(length)
                if (from > 1) from += length - 2
                from += op
                repeat(length) { out[--op] = out[--from] }
            }
        }
    }
}
