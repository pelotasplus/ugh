package dev.pelotasplus.ugh

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import dev.pelotasplus.ugh.data.CavemanType
import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.data.LevelEnemy
import dev.pelotasplus.ugh.rules.ActorState
import dev.pelotasplus.ugh.rules.Difficulty
import dev.pelotasplus.ugh.rules.EnemyState
import dev.pelotasplus.ugh.rules.Keys
import dev.pelotasplus.ugh.rules.World

internal fun JsonObject.int(name: String) = getValue(name).jsonPrimitive.int
private fun JsonArray.ints() = map { it.jsonPrimitive.int }

/** A recorded play: ../tools/export.py golden, or ../tools/world.py live --shots. */
internal class Replay(private val json: JsonObject) {
    val rows: List<JsonObject> = json.getValue("log").jsonArray.map { it.jsonObject }
    val players = json.int("mode")

    fun world(data: GameData, clockSeconds: Int = 0) = World(
        data, (if (players == 1) data.onePlayerLevels else data.teamLevels)[json.int("level")], players,
        Difficulty.entries[json.int("difficulty") + 1], // the original has no SUPER EASY
        classic = json["classic"]?.jsonPrimitive?.boolean ?: true, clockSeconds = clockSeconds,
    )

    /** Plays it all. [afterStep] gets the row recorded at the end of a frame, if any, before its changes are applied. */
    fun play(world: World, afterStep: (frame: Int, row: JsonObject?) -> Unit) {
        var keys = emptyArray<Keys>()
        var frame = 0
        for (row in rows) {
            while (frame < row.int("frame")) {
                world.step(*keys)
                frame++
                if (frame < row.int("frame")) afterStep(frame, null)
            }
            row["rain"]?.jsonObject?.let { takeRain(world, it) }
            afterStep(frame, row)
            row["reset"]?.jsonObject?.let {
                world.fade = it.int("fade")
                world.brightness = it.int("bright")
                world.isCleared = false
                world.fuel = it.int("fuel")
                world.cavemenLeft = it.int("left")
            }
            row["place"]?.jsonArray?.forEach { place(world, it.jsonArray.ints()) }
            row["keys"]?.jsonArray?.let { all -> keys = all.map { keys(it.jsonPrimitive.content) }.toTypedArray() }
        }
    }

    private fun place(world: World, p: List<Int>) = world.crafts[p[0]].run {
        x = p[1]
        y = p[2]
        row = y shr 5
        speedX = 0
        speedY = 0
        landed = p[3]
    }

    private fun takeRain(world: World, from: JsonObject) {
        val rain = world.rain!!
        from.getValue("rng").jsonArray.ints().forEachIndexed { i, v -> rain.random[i] = v }
        from.getValue("rain").jsonArray.forEachIndexed { i, d ->
            rain.places[i] = d.jsonArray.ints()[0]
            rain.shifts[i] = d.jsonArray.ints()[1]
        }
        rain.limit = from.int("limit")
    }

    private fun keys(s: String) = Keys('U' in s, 'D' in s, 'L' in s, 'R' in s, 'F' in s)
}

private fun CavemanType.address() = when (this) {
    CavemanType.A -> 0x7720
    CavemanType.A_SWIMMING -> 0x776A
    CavemanType.B -> 0x77B4
    CavemanType.B_SWIMMING -> 0x77FE
    CavemanType.C -> 0x7848
    CavemanType.C_SWIMMING -> 0x7892
}

private val ACTOR_CODES = mapOf(
    ActorState.HIDDEN to 0x1509, ActorState.OUT_OF_DOOR to 0x1582, ActorState.WAIT to 0x15D7, ActorState.SHOW_SIGN to 0x172A,
    ActorState.PUZZLED to 0x180A, ActorState.WALK_TO_CRAFT to 0x18E6, ActorState.RIDE to 0x1A42, ActorState.TO_DOOR to 0x1B29,
    ActorState.INTO_DOOR to 0x1BD6, ActorState.GONE to 0x1C0E, ActorState.FALL to 0x1DD5, ActorState.FLOAT to 0x1F43,
    ActorState.SIGN_AFLOAT to 0x1FE2, ActorState.PUZZLED_AFLOAT to 0x2068, ActorState.SWIM to 0x20C1, ActorState.SINK to 0x1EC0,
    ActorState.STONE_LIES to 0x1C27, ActorState.STONE_ABOARD to 0x1C6B, ActorState.STONE_FALLS to 0x1CEE,
)

private val ENEMY_CODES = mapOf(
    EnemyState.FLYER_AWAY to 0x239F, EnemyState.FLYER_CRIES to 0x23D9, EnemyState.FLYER_FLIES to 0x2493,
    EnemyState.FLYER_FALLS to 0x255E, EnemyState.CHARGER_WALKS to 0x25C9, EnemyState.CHARGER_SNORTS to 0x2681,
    EnemyState.CHARGER_CHARGES to 0x2748, EnemyState.CHARGER_STOPS to 0x2844, EnemyState.CHARGER_OUT to 0x2914,
    EnemyState.BLOWER_BLOWS to 0x2973, EnemyState.BLOWER_OUT to 0x2A76, EnemyState.TREE_STANDS to 0x2AB5,
    EnemyState.TREE_SHAKEN to 0x2B58, EnemyState.TREE_BARE to 0x2B7E,
)

/** The world under the names of ../tools/world.py. Lists the game keeps as pointers are left out here, see [progress]. */
internal fun snapshot(w: World): Map<String, Int> = buildMap {
    put("bright", w.brightness)
    put("fade", w.fade)
    put("left", w.cavemenLeft)
    put("won", if (w.isCleared) 0xFE else 0)
    put("level", w.waterLevel)
    put("water", w.waterRow)
    put("fuel", w.fuel)
    put("score", w.score.toShort().toInt())
    put("lives", w.lives)
    put("mult", w.multiplier)
    put("half", if (w.oddFrame) 1 else 0)
    put("busy", if (w.waterMoved) 1 else 0)
    w.crafts.forEachIndexed { i, c ->
        fun put(name: String, v: Int) { this["craft$i.$name"] = v }
        put("x", c.x); put("y", c.y); put("py", c.row); put("spr", c.sprite); put("rotor", c.rotor); put("thrust", c.thrust)
        put("landed", c.landed); put("cargo", c.cargo); put("sign", c.sign); put("fare", c.fare); put("least", c.minFare)
        put("vx", c.speedX); put("vy", c.speedY)
    }
    w.actors.forEachIndexed { i, a ->
        fun put(name: String, v: Int) { this["actor$i.$name"] = v }
        put("type", a.type?.address() ?: 0x78DC); put("state", ACTOR_CODES.getValue(a.state))
        put("frm", a.from); put("to", a.to); put("delay", a.delay); put("x", a.x); put("y", a.y)
        put("px", a.pixelX); put("py", a.pixelY); put("a", a.frame); put("at", a.frameTimer); put("spr", a.sprite)
        put("bubble", a.bubble); put("vy", a.speedY); put("late", a.hurry)
        // One word in the original; it only means something in these states.
        when (a.state) {
            ActorState.RIDE, ActorState.STONE_ABOARD -> put("t", 2 * a.craft)
            ActorState.WAIT, ActorState.SHOW_SIGN, ActorState.PUZZLED, ActorState.SIGN_AFLOAT, ActorState.PUZZLED_AFLOAT -> put("t", a.timer)
            else -> Unit
        }
    }
    w.enemies.forEachIndexed { i, e ->
        fun put(name: String, v: Int) { this["enemy$i.$name"] = v }
        put("state", ENEMY_CODES.getValue(e.state)); put("plat", e.platform); put("x", e.x); put("y", e.y); put("v", e.speed)
        put("t", e.timer); put("a", e.frame); put("at", e.frameTimer); put("spr", e.sprite)
        put("dir", if (e.kind is LevelEnemy.Flyer) e.target else if (e.facesRight) 2 else 0)
    }
    w.items.forEachIndexed { i, t ->
        if (t == null) return@forEachIndexed
        fun put(name: String, v: Int) { this["item$i.$name"] = v }
        put("kind", 0x7970 + 20 * t.kind); put("state", if (t.lies) 0x2CA9 else 0x2BE4); put("spr", t.sprite)
        put("x", t.x); put("y", t.y); put("vx", if (t.lies) t.timeLeft else t.speedX); put("vy", t.speedY)
    }
    w.platforms.forEachIndexed { i, p -> put("plat$i.who", p.owner) }
}

/** Position in the lists: the originals are pointers, so compare how far they moved since the first look. */
internal fun progress(w: World): Map<String, Int> = buildMap {
    w.actors.forEachIndexed { i, a -> if (!a.isStone) put("actor$i.trip", 4 * a.leg) }
    w.enemies.forEachIndexed { i, e -> if (e.kind is LevelEnemy.Tree) put("enemy$i.list", 2 * e.nextItem) }
}

internal fun states(state: JsonElement): Map<String, Int> = state.jsonObject.mapValues { it.value.jsonPrimitive.int }
