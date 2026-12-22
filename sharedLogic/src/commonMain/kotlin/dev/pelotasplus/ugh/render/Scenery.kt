package dev.pelotasplus.ugh.render

import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.data.TextScreen
import dev.pelotasplus.ugh.data.fontSprite

private const val TILES_PER_ROW = 20
private const val TILE_WIDTH = 16
private const val TILE_HEIGHT = 12

/** Without the row of numbers below. */
internal const val SCENE_HEIGHT = 192

/** One 20x16 tile screen; fills 192 rows. */
fun Framebuffer.drawMap(data: GameData, screen: Int, waterRow: Int) {
    data.maps[screen].forEachIndexed { i, tile ->
        draw(data.sprites[tile], i % TILES_PER_ROW * TILE_WIDTH, i / TILES_PER_ROW * TILE_HEIGHT, waterRow)
    }
}

/** The moving surface. Call [draw] once a frame. */
internal class WaterLine(private val data: GameData) {
    private var frame = 0
    private var timer = 0

    fun draw(out: Framebuffer, waterRow: Int) {
        if (--timer < 0) {
            timer = FRAMES - 1
            frame = (frame + 2) % 3
        }
        out.drawWaterLine(data, waterRow, frame)
    }

    private companion object {
        const val FRAMES = 7
    }
}

/** [frame] 0..2. */
fun Framebuffer.drawWaterLine(data: GameData, waterRow: Int, frame: Int) {
    if (waterRow in 0 until height) data.waterLine[frame].copyInto(pixels, waterRow * width)
}

fun Framebuffer.drawText(data: GameData, text: String, x: Int, y: Int, waterRow: Int = Int.MAX_VALUE) {
    text.forEachIndexed { i, c -> draw(data.sprites[fontSprite(c)], x + 16 * i, y, waterRow) }
}

/** "Ugh!" between two craft. */
internal fun Framebuffer.drawTitle(data: GameData, waterRow: Int) {
    draw(data.sprites[0xD7], 16, 0, waterRow)
    draw(data.sprites[0xD8], 227, 0, waterRow)
    draw(data.sprites[0xD6], 97, 0, waterRow)
}

fun Framebuffer.drawTextScreen(data: GameData, screen: TextScreen) {
    if (screen.hasTitle) drawTitle(data, screen.waterRow)
    for (line in screen.lines) drawText(data, line.text, line.x, line.y, screen.waterRow)
}
