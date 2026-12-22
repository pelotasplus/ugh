package dev.pelotasplus.ugh.render

import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.data.TextScreen
import dev.pelotasplus.ugh.data.fontSprite

private const val TILES_PER_ROW = 20
private const val TILE_WIDTH = 16
private const val TILE_HEIGHT = 12

/** One 20x16 tile screen; fills 192 rows. */
fun Framebuffer.drawMap(data: GameData, screen: Int, waterRow: Int) {
    data.maps[screen].forEachIndexed { i, tile ->
        draw(data.sprites[tile], i % TILES_PER_ROW * TILE_WIDTH, i / TILES_PER_ROW * TILE_HEIGHT, waterRow)
    }
}

/** The moving surface; [frame] 0..2. */
fun Framebuffer.drawWaterLine(data: GameData, waterRow: Int, frame: Int) {
    if (waterRow in 0 until height) data.waterLine[frame].copyInto(pixels, waterRow * width)
}

fun Framebuffer.drawText(data: GameData, text: String, x: Int, y: Int, waterRow: Int = Int.MAX_VALUE) {
    text.forEachIndexed { i, c -> draw(data.sprites[fontSprite(c)], x + 16 * i, y, waterRow) }
}

fun Framebuffer.drawTextScreen(data: GameData, screen: TextScreen) {
    if (screen.hasTitle) {
        draw(data.sprites[0xD7], 16, 0, screen.waterRow)
        draw(data.sprites[0xD8], 227, 0, screen.waterRow)
        draw(data.sprites[0xD6], 97, 0, screen.waterRow)
    }
    for (line in screen.lines) drawText(data, line.text, line.x, line.y, screen.waterRow)
}
