package dev.pelotasplus.ugh.render

import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.data.LevelEnemy
import dev.pelotasplus.ugh.rules.Rain
import dev.pelotasplus.ugh.rules.World

private const val HEIGHT = 192
private const val RAIN_COLOR: Byte = 0x5B
private const val WATER_FRAMES = 7

/** Draws a [World] the way the original does. Call [draw] once after each step. */
class LevelRenderer(private val data: GameData) {
    private val scene = Framebuffer(320, HEIGHT)
    private val background = Framebuffer(320, HEIGHT)
    private var backgroundOf: Pair<Int, Int>? = null
    private var waterFrame = 0
    private var waterTimer = 0

    fun draw(world: World, out: Framebuffer) {
        world.beforeDrawing()
        val water = world.waterRow
        val key = world.level.screen to water
        if (backgroundOf != key) {
            background.clear()
            background.drawMap(data, world.level.screen, water)
            backgroundOf = key
        }
        background.pixels.copyInto(scene.pixels)

        fun put(sprite: Int, x: Int, y: Int) {
            if (sprite >= 0) scene.draw(data.sprites[sprite], x shr 5, y shr 5, water)
        }
        for (a in world.actors) if (a.y shr 5 > -11) put(a.sprite, a.x, a.y)
        val (standing, moving) = world.enemies.partition { it.kind is LevelEnemy.Tree || it.kind is LevelEnemy.Blower }
        for (e in standing) put(e.sprite, e.x, e.y)
        for (c in world.crafts) if (c.row > -20) scene.draw(data.sprites[c.sprite], c.x shr 5, c.row, water)
        for (e in moving) put(e.sprite, e.x, e.y)
        for (i in world.items.reversed()) if (i != null) put(i.sprite, i.x, i.y)
        for (a in world.actors) if (a.sprite >= 0) put(a.bubble, a.x + 11 * 32, a.y - 13 * 32)
        world.rain?.let { drawRain(it, water) }

        if (--waterTimer < 0) {
            waterTimer = WATER_FRAMES - 1
            waterFrame = (waterFrame + 2) % 3
        }
        scene.drawWaterLine(data, water, waterFrame)
        scene.pixels.copyInto(out.pixels)
    }

    private fun drawRain(rain: Rain, water: Int) {
        for (i in 0..minOf(water, HEIGHT)) {
            val x = rain.x(i)
            val y = rain.y(i)
            if (x < scene.width && y < HEIGHT) scene.pixels[y * scene.width + x] = RAIN_COLOR
        }
    }
}
