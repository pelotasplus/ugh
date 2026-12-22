package dev.pelotasplus.ugh

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import dev.pelotasplus.ugh.data.*

/** The imported data in the shape of the reference export (tools/export.py). */
internal fun json(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is JsonElement -> v
    is Number -> JsonPrimitive(v)
    is String -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is IntArray -> JsonArray(v.map(::json))
    is ByteArray -> JsonArray(v.map { json(it.toInt() and 0xFF) })
    is List<*> -> JsonArray(v.map(::json))
    is Map<*, *> -> JsonObject(v.entries.associate { it.key.toString() to json(it.value) })
    else -> error("no JSON for $v")
}

private fun obj(vararg p: Pair<String, Any?>) = json(mapOf(*p))

private val CavemanType.label get() = name.replace("_SWIMMING", " swimming")

private fun itemId(i: Int) = "%04x".format(0x7970 + 20 * i)

internal fun levelJson(level: Level, index: Int, mode: String) = obj(
    "index" to index, "mode" to mode, "password" to level.password, "title" to level.title.map { it.text },
    "screen" to level.screen, "cavemen_needed" to level.cavemenNeeded, "wind" to level.wind,
    "water_level" to level.waterLevel, "water_speed" to level.waterSpeed, "craft" to level.crafts.map { listOf(it.x, it.y) },
    "platforms" to level.platforms.map {
        obj("x1" to it.x1, "x2" to it.x2, "y" to it.y, "door_x" to it.doorX, "wait_x" to it.waitX, "anchor_x" to it.anchorX, "sign" to it.sign)
    },
    "actors" to level.actors.map {
        when (it) {
            is LevelActor.Stone -> obj("type" to "stone", "platform" to it.platform)
            is LevelActor.Caveman -> obj("type" to it.type.label, "stops" to it.stops, "wait_frames" to it.waitFrames)
        }
    },
    "enemies" to level.enemies.map {
        when (it) {
            is LevelEnemy.Tree -> obj("type" to "tree", "platform" to it.platform, "items" to it.items.map(::itemId))
            is LevelEnemy.Flyer -> obj("type" to "flyer", "wait_frames" to it.waitFrames, "speed" to it.speed)
            is LevelEnemy.Charger -> obj("type" to "charger", "platform" to it.platform, "speed" to it.speed)
            is LevelEnemy.Blower -> obj("type" to "blower", "x" to it.x, "y" to it.y)
        }
    },
)

internal fun cavemenJson(g: GameData) = json(
    g.cavemen.entries.associate { (type, s) ->
        type.label to obj(
            "w" to s.width, "h" to s.height, "hx" to s.hotX, "hy" to s.hotY, "fare" to s.fare, "fare_min" to s.minFare,
            "swim_frames" to s.swimFrames, "cargo_icon" to s.cargoIcon, "becomes" to s.becomes.label,
        )
    },
)

internal fun itemsJson(g: GameData) = json(
    g.items.withIndex().associate { (i, it) ->
        itemId(i) to obj(
            "w" to it.width, "h" to it.height, "launch" to it.launch, "value" to it.value, "sprite" to it.sprite,
            "kind" to it.kind.name.lowercase(),
        )
    },
)

internal fun animationsJson(g: GameData): JsonElement {
    val a = g.animations
    val out = mutableMapOf<String, Any?>(
        "craft 1" to a.crafts[0], "craft 2" to a.crafts[1], "blower" to a.blower, "blower out" to a.blowerOut,
        "tree" to a.tree, "tree hit" to a.treeHit,
    )
    fun sided(name: String, s: Sided) {
        out["$name left"] = s.left
        out["$name right"] = s.right
    }
    sided("flyer", a.flyer)
    sided("flyer shot", a.flyerShot)
    with(a.charger) {
        sided("charger walk", walk)
        sided("charger charge", charge)
        sided("charger stop", stop)
        sided("charger snort", snort)
        sided("charger out", this.out)
    }
    for ((type, c) in a.cavemen) {
        val name = "caveman ${type.label}"
        out["$name ${if ("SWIMMING" in type.name) "fall and sink" else "stand"}"] = c.stand
        out["$name call"] = c.call
        sided(name, c.walk)
        out["$name out of door"] = c.outOfDoor
        out["$name into door"] = c.intoDoor
    }
    return json(out)
}

internal fun textScreens(g: GameData): Map<String, TextScreen> = buildMap {
    put("menu", g.texts.menu(1, 0))
    put("options", g.texts.options(0, 0))
    for (i in 0 until Texts.CREDITS) put("credits${i + 1}", g.texts.credits(i))
    put("scores", g.texts.defaultScores())
    put("name", g.texts.nameEntry())
    put("getready", g.texts.getReady(1, g.onePlayerLevels[0]))
    put("gameover", g.texts.gameOver())
}

internal fun textsJson(g: GameData) = json(
    textScreens(g).mapValues { (_, s) ->
        obj("water_row" to s.waterRow, "header" to s.hasTitle, "lines" to s.lines.map { obj("text" to it.text, "x" to it.x, "y" to it.y) })
    } + ("labels" to obj("difficulty" to g.texts.difficulties, "mode" to g.texts.modes, "device" to g.texts.devices)),
)

internal fun cutscenesJson(g: GameData) = json(
    g.cutscenes.entries.associate { (id, c) ->
        id.name.lowercase() to obj(
            "screen" to c.screen, "water_row" to c.waterRow, "header" to c.hasTitle,
            "actors" to c.actors.map { a ->
                obj(
                    "x" to a.x, "y" to a.y, "frames_per_step" to a.framesPerStep,
                    "special" to when (a.special) {
                        null -> null
                        CutsceneSpecial.ENDS_SCENE_WHEN_HIDDEN -> "ends the scene when hidden"
                        CutsceneSpecial.CROPPED_AT_RIGHT_EDGE -> "crop at the right edge"
                    },
                    "script" to a.script.map {
                        when (it) {
                            is CutsceneStep.Show -> listOf(it.sprite, it.dx, it.dy)
                            is CutsceneStep.Repeat -> listOf("repeat", it.times)
                            CutsceneStep.EndRepeat -> listOf("end")
                        }
                    },
                )
            },
        )
    },
)

internal val SoundId.file
    get() = when (this) {
        SoundId.MUSIC_TITLE -> "music-title"
        SoundId.MUSIC_GAME -> "music-game"
        SoundId.MUSIC_ENDING -> "music-ending-highscore"
        SoundId.JINGLE_GET_READY -> "jingle-get-ready"
        SoundId.JINGLE_GAME_OVER -> "jingle-game-over"
        SoundId.FLYER_WARNING -> "sfx-flyer-warning"
        SoundId.FLYER_WINGS -> "sfx-flyer-wings"
        SoundId.BLOWER -> "sfx-blower"
        SoundId.ITEM -> "sfx-item"
        SoundId.STONE -> "sfx-stone"
    }

internal fun eventsJson(s: Sound) = json(
    s.events.map {
        when (it) {
            is SoundEvent.Wait -> listOf("wait", it.ticks)
            is SoundEvent.NoteOn -> listOf("on", it.channel, it.value)
            is SoundEvent.NoteOff -> listOf("off", it.channel)
            is SoundEvent.Volume -> listOf("vol", it.channel, it.volume)
            is SoundEvent.Patch -> listOf("patch", it.channel, it.registers.joinToString("") { b -> "%02x".format(b) })
            is SoundEvent.Tempo -> listOf("tempo", it.divisor)
        }
    },
)
