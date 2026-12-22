package dev.pelotasplus.ugh.data

/** The file is not a game we can read. The message is shown to the player. */
class ImportException(message: String) : Exception(message)

/** Little-endian view of [data] starting at [base]. */
internal class Bytes(private val data: ByteArray, private val base: Int = 0) {
    fun at(offset: Int) = Bytes(data, base + offset)

    // Explicit: an array overrun on Wasm is a trap, not an exception.
    fun u8(o: Int): Int {
        if (base + o !in data.indices) throw ImportException("The file ends too early.")
        return data[base + o].toInt() and 0xFF
    }

    fun s8(o: Int): Int = u8(o).toByte().toInt()
    fun u16(o: Int): Int = u8(o) or (u8(o + 1) shl 8)
    fun s16(o: Int): Int = u16(o).toShort().toInt()
    fun be16(o: Int): Int = (u8(o) shl 8) or u8(o + 1)
    fun be32(o: Int): Int = (be16(o) shl 16) or be16(o + 2)
    fun ascii(o: Int, n: Int): String = CharArray(n) { u8(o + it).toChar() }.concatToString()

    fun copy(o: Int, n: Int): ByteArray {
        if (n < 0 || base + o < 0 || base + o + n > data.size) throw ImportException("The file ends too early.")
        return data.copyOfRange(base + o, base + o + n)
    }

    /** Bytes up to the next 0, as numbers. */
    fun cstr(o: Int): IntArray {
        var n = 0
        while (u8(o + n) != 0) n++
        return IntArray(n) { u8(o + it) }
    }

    /** Start of zero-terminated string [n] in a run of them. */
    fun skipStrings(o: Int, n: Int): Int {
        var p = o
        repeat(n) { p += cstr(p).size + 1 }
        return p
    }

    /** Words up to 0xFFFF. */
    fun words(o: Int): List<Int> = generateSequence(o) { it + 2 }.map(::u16).takeWhile { it != 0xFFFF }.toList()
}
