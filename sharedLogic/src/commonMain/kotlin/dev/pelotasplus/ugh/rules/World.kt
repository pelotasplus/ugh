package dev.pelotasplus.ugh.rules

import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.data.Level
import dev.pelotasplus.ugh.data.LevelActor
import dev.pelotasplus.ugh.data.LevelEnemy
import dev.pelotasplus.ugh.data.SoundId
import dev.pelotasplus.ugh.render.Framebuffer
import dev.pelotasplus.ugh.render.drawMap

/**
 * One attempt at a level: call [step] 70 times a second. A port of the
 * original's rules, frame for frame; see THE STATE MACHINES in ugh.chani and
 * ../tools/world.py, against which it is tested.
 *
 * [classic] keeps three bugs of the original (ugh.chani, THE CLASSIC SWITCH).
 * [clockSeconds] seeds the rain, the only random thing.
 */
class World(
    internal val data: GameData,
    val level: Level,
    val players: Int = 1,
    internal val difficulty: Difficulty = Difficulty.MEDIUM,
    score: Int = 0,
    lives: Int = 3,
    multiplier: Int = 1,
    internal val classic: Boolean = false,
    clockSeconds: Int = 0,
    lastWaterRow: Int = 0,
) {
    var score = score; internal set
    var lives = lives; internal set
    var multiplier = multiplier; internal set
    var fuel = FULL_TANK; internal set
    var cavemenLeft = level.cavemenNeeded; internal set
    var deliveries = 0; internal set
    var isCleared = false; internal set

    /** 0..256 is the picture's brightness; below 0 the attempt is over. */
    var brightness = 0; internal set
    internal var fade = 2

    /** In 1/32 px. */
    internal var waterLevel = level.waterLevel
    var waterRow = waterLevel shr 5; internal set
    internal var oddFrame = false
    internal var waterMoved = false
    private var burnsFuel = true

    val crafts = List(players) { Craft(it, level.crafts[it].x, level.crafts[it].y) }
    val platforms = level.platforms.map(::PlatformState)
    val actors = level.actors.map(::actor)
    val enemies = level.enemies.map(::enemy)
    val items = arrayOfNulls<FlyingItem>(12)
    val rain = if (level.wind == 0) null else Rain(level.wind, waterRow, data.constants.rngSeed, clockSeconds, lastWaterRow)

    /** Sounds to start or stop because of the last step. */
    val sounds = mutableListOf<SoundCue>()

    private val walls = Framebuffer(320, 192).apply { drawMap(data, level.screen, waterRow) }.pixels
    private var drawn = true

    val isOver get() = brightness < 0

    init {
        // The enter work of all; nobody is seen before the first frame.
        enemies.forEach(::enter)
        actors.forEach { if (it.isStone) lieDown(it) else nextLeg(it) }
        for (e in enemies) e.sprite = -1
    }

    /** [keys] by player. */
    fun step(vararg keys: Keys) {
        beforeDrawing()
        drawn = false
        sounds.clear()
        if (brightness <= FULL_BRIGHTNESS) brightness += fade
        score = minOf(score, MAX_SCORE)
        if (fuel < 0) {
            fuel = -1
            endAttempt()
        }
        stepWater()
        for (c in crafts) c.keys = keys.getOrElse(c.index) { Keys.NONE }
        val tank = fuel
        if (brightness > CONTROL_FROM || fade <= 0) for (c in crafts) stepCraft(c)
        if (difficulty == Difficulty.SUPER_EASY) {
            if (!burnsFuel) fuel = tank
            burnsFuel = !burnsFuel
        }
        actors.forEachIndexed { i, a -> stepActor(a, i) }
        for (e in enemies) stepEnemy(e)
        stepItems()
    }

    /** ESC: no more lives. */
    fun quit() {
        if (fade < 0) return
        lives = 0
        endAttempt()
    }

    internal fun endAttempt() {
        if (fade >= 0) {
            fade = -2
            brightness -= 2
        }
    }

    /** The original moves rain and rotors on in its drawing pass; done by the next [step] if nobody draws. */
    internal fun beforeDrawing() {
        if (drawn) return
        drawn = true
        rain?.step(waterRow)
        for (a in actors) if (a.sprite >= 0) {
            a.pixelX = a.x shr 5
            a.pixelY = a.y shr 5
        }
        for (c in crafts) {
            c.rotor -= minOf(c.thrust, 90)
            if (c.rotor < 0) {
                c.rotor += 200
                val frames = data.animations.crafts[c.index]
                c.sprite = if (c.sprite == frames.last()) frames.first() else c.sprite + 1
            }
        }
    }

    private fun stepWater() {
        if (waterMoved) { // busy re-tinting: no flow, and the frame does not count
            waterMoved = false
            return
        }
        oddFrame = !oddFrame
        if (!oddFrame) waterLevel = maxOf(waterLevel + level.waterSpeed, 0)
        val row = waterLevel shr 5
        waterMoved = row != waterRow
        waterRow = row
    }

    /** Of everything that decides how the game goes on. */
    internal fun checksum(): Int {
        var sum = 17
        fun add(vararg values: Int) = values.forEach { sum = 31 * sum + it }
        add(score, lives, multiplier, fuel, cavemenLeft, deliveries, brightness, fade, waterLevel, waterRow)
        add(if (oddFrame) 1 else 0, if (waterMoved) 1 else 0, if (burnsFuel) 1 else 0)
        for (c in crafts) add(c.x, c.y, c.row, c.speedX, c.speedY, c.landed, c.cargo, c.sign, c.fare, c.minFare)
        for (p in platforms) add(p.owner)
        for (a in actors) {
            add(a.type?.ordinal ?: -1, a.state.ordinal, a.x, a.y, a.pixelX, a.pixelY, a.sprite, a.frame, a.frameTimer)
            add(a.leg, a.from, a.to, a.timer, a.craft, a.delay, a.speedY, a.hurry)
        }
        for (e in enemies) {
            add(e.state.ordinal, e.x, e.y, e.speed, if (e.facesRight) 1 else 0, e.target, e.timer, e.nextItem, e.sprite, e.frame, e.frameTimer)
        }
        for (i in items) if (i == null) add(-1) else add(i.kind, i.x, i.y, i.speedX, i.speedY, i.timeLeft, if (i.lies) 1 else 0)
        rain?.random?.let { add(*it) }
        return sum
    }

    // ---- helpers

    /** 0 floating, above 0 submerged. */
    internal fun depth(c: Craft) = c.row - waterRow + 18

    internal fun isWall(x: Int, y: Int) = x in 0 until 320 && y in 0 until 192 && walls[y * 320 + x] < 0

    /** First craft in contact with a thing of this size and half box (px) at [x], [y]. */
    internal fun touching(x: Int, y: Int, w: Int, h: Int, halfX: Int, halfY: Int): Craft? = crafts.firstOrNull { c ->
        c.y <= y + h * 32 && c.y >= y + (h - 2 * halfY) * 32 - 0x280 &&
            c.x <= x + (w + halfX) * 32 - 0xA0 && c.x >= x + (w - halfX) * 32 - 0x340
    }

    internal fun play(id: SoundId) {
        sounds += SoundCue.Start(id)
    }

    internal fun stop(id: SoundId) {
        sounds += SoundCue.Stop(id)
    }

    private fun actor(a: LevelActor): Actor = when (a) {
        is LevelActor.Caveman -> Actor(a.type, a.stops, a.waitFrames)
        is LevelActor.Stone -> Actor(null, emptyList(), emptyList()).apply {
            val p = level.platforms[a.platform]
            x = (p.anchorX - 8) * 32
            y = (p.y - STONE_HEIGHT) * 32
        }
    }

    private fun enemy(e: LevelEnemy): Enemy = when (e) {
        is LevelEnemy.Tree -> level.platforms[e.platform].let { Enemy(e, e.platform, (it.anchorX - 16) * 32, (it.y - 24) * 32) }
        is LevelEnemy.Flyer -> Enemy(e, 0, 0, 0).apply { speed = e.speed }
        is LevelEnemy.Charger -> level.platforms[e.platform].let { p ->
            Enemy(e, e.platform, (p.anchorX - 16) * 32, (p.y - 22) * 32).apply { speed = e.speed }
        }
        is LevelEnemy.Blower -> Enemy(e, 0, e.x, e.y)
    }

    companion object {
        const val FULL_TANK = 23_099
        const val FULL_BRIGHTNESS = 0x100
        private const val CONTROL_FROM = 0xC0
        private const val MAX_SCORE = 999_999
        internal const val STONE_HEIGHT = 11

        /** Below the picture. */
        internal const val BOTTOM = 192 * 32
        internal const val RIGHT = 320 * 32
    }
}
