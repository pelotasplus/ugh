package dev.pelotasplus.ugh.render

import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.rules.World

private const val TOP = 192
private const val DIGIT = 0xCC
private const val FUEL_COLOR: Byte = 0x32
private const val FUEL_PER_PIXEL = 700

/** The 8 lines under the picture. Like the original it corrects only one field per frame, so numbers trail a little. */
class Hud(private val data: GameData, private val players: Int) {
    private var lives = -1
    private var score = -1
    private var cavemen = -1
    private val cargo = IntArray(players) { -1 }
    private val signs = IntArray(players)
    private var fare = -1
    private var multiplier = -1
    private var fuel = 0
    private var deliveries = -1

    /** Call before each [World.step]. */
    fun update(world: World) {
        lives = world.lives
        if (world.fuel >= 0) fuel = world.fuel / FUEL_PER_PIXEL
        when {
            world.score != score -> score = world.score
            world.cavemenLeft != cavemen -> cavemen = world.cavemenLeft
            else -> {
                val changed = world.crafts.firstOrNull { it.cargo != cargo[it.index] }
                if (changed != null) {
                    cargo[changed.index] = changed.cargo
                    signs[changed.index] = changed.sign
                    return
                }
                val carrier = world.crafts.firstOrNull { !it.isEmpty }
                if (carrier != null) fare = carrier.fare else if (world.deliveries != deliveries) fare = 0
                deliveries = world.deliveries
                multiplier = world.multiplier
            }
        }
    }

    fun draw(out: Framebuffer) {
        out.pixels.fill(0, TOP * out.width, out.pixels.size)
        val team = players == 2
        fun put(sprite: Int, x: Int, y: Int = 1) = out.draw(data.sprites[sprite], x, TOP + y)
        fun number(value: Int, digits: Int, x: Int) {
            if (value < 0) return // not shown yet
            value.toString().padStart(digits, '0').forEachIndexed { i, c -> put(DIGIT + (c - '0'), x + 6 * i, 2) }
        }
        put(if (team) 0xB0 else 0xAE, 0)
        put(if (team) 0xB1 else 0xAF, 255)
        number(lives, 2, 33)
        number(score, 6, if (team) 114 else 118)
        number(cavemen, 2, if (team) 169 else 177)
        number(fare, 4, if (team) 232 else 244)
        number(multiplier, 2, if (team) 305 else 290)
        if (cargo[0] >= 0) {
            put(0xB2 + cargo[0], if (team) 215 else 224)
            put(0xB7 + signs[0], if (team) 199 else 208)
        }
        if (team && cargo[1] >= 0) {
            put(0xBF + cargo[1], 258)
            put(0xC4 + signs[1], 274)
        }
        for (y in 3..5) ((TOP + y) * out.width + 64).let { out.pixels.fill(FUEL_COLOR, it, it + fuel) }
    }
}
