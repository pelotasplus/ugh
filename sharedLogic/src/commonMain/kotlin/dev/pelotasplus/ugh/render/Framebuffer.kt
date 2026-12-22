package dev.pelotasplus.ugh.render

/** 8-bit picture of palette numbers. Bit 7 = solid (collision), bit 6 = under water. */
class Framebuffer(val width: Int = 320, val height: Int = 200) {
    val pixels = ByteArray(width * height)

    fun clear(color: Byte = 0) = pixels.fill(color)

    /** Skips 0 and tints rows strictly below [waterRow]. Clips on all sides. */
    fun draw(sprite: Sprite, x: Int, y: Int, waterRow: Int = Int.MAX_VALUE) {
        for (sy in 0 until sprite.height) {
            val row = y + sy
            if (row !in 0 until height) continue
            val tint = if (row > waterRow) 0x40 else 0
            for (sx in 0 until sprite.width) {
                val column = x + sx
                val v = sprite.pixels[sy * sprite.width + sx].toInt()
                if (v != 0 && column in 0 until width) pixels[row * width + column] = (v or tint).toByte()
            }
        }
    }
}

fun Framebuffer.toArgb(palette: Palette): IntArray = IntArray(pixels.size) { palette.argb(pixels[it].toInt() and 0xFF) }
