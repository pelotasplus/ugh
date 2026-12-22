package dev.pelotasplus.ugh.rules

private const val DROPS = 193
private const val ROW = 96 // four pixels a byte: 384 wide, 320 seen
private const val WARM_UP = 577

/** One drop per row above the water, moving with the [wind]. */
class Rain internal constructor(private val wind: Int, waterRow: Int, seed: List<Int>, clockSeconds: Int, lastWaterRow: Int) {
    /** row * 96 + x / 4, and x % 4. */
    internal val places = IntArray(DROPS)
    internal val shifts = IntArray(DROPS)
    internal val random = seed.toIntArray().also { it[0] = (clockSeconds and 0xFF shl 8) or (it[0] and 0xFF) }
    
    /** The surface as last drawn. The drops start under [lastWaterRow], the one of the screen before. */
    internal var limit = lastWaterRow * ROW

    init {
        for (i in DROPS - 1 downTo 0) restart(i, waterRow)
        repeat(WARM_UP) { move(waterRow) }
    }

    /** Column of drop [i], and its row; the column can be out of sight. */
    fun x(i: Int) = places[i] % ROW * 4 + shifts[i]
    fun y(i: Int) = places[i] / ROW

    internal fun step(waterRow: Int) {
        move(waterRow)
        limit = waterRow * ROW
    }

    private fun move(waterRow: Int) {
        val direction = if (wind == 2) 1 else -1
        for (i in waterRow + 1 downTo 0) {
            val speed = if (i % 2 == 0) 3 else 2
            var place = places[i] + ROW * speed
            val x = shifts[i] + direction * speed
            if (x !in 0..3) place += direction
            if (place and 0xFFFF < limit) {
                places[i] = place
                shifts[i] = x and 3
            } else {
                restart(i, waterRow)
            }
        }
    }

    private fun restart(i: Int, waterRow: Int) {
        val r = next(320 + waterRow)
        val x = if (r < 320) r else if (wind == 1) 319 else 0
        places[i] = maxOf(r - 320, 0) * ROW + (x shr 2)
        shifts[i] = x and 3
    }

    /** 0 until [n]. The original's generator: four words, each adding the carry of the one before. */
    private fun next(n: Int): Int {
        val s = random
        var sum = n + s[0]
        val first = sum and 0xFFFF
        for (k in 1..3) {
            sum = s[k] + (sum and 0xFFFF) + (sum shr 16)
            s[k] = sum and 0xFFFF
        }
        s[0] = (first + (sum and 0xFFFF) + (sum shr 16)) and 0xFFFF
        return s[0] * n ushr 16
    }
}
