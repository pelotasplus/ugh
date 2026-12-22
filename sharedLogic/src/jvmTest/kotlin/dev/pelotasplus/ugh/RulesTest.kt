package dev.pelotasplus.ugh

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import dev.pelotasplus.ugh.render.Framebuffer
import dev.pelotasplus.ugh.render.Hud
import dev.pelotasplus.ugh.render.LevelRenderer
import dev.pelotasplus.ugh.render.drawMap
import dev.pelotasplus.ugh.rules.EnemyState
import dev.pelotasplus.ugh.rules.World
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

class RulesTest {
    private val data get() = Original.game

    /** Every field every 10 frames, with and without the original's bugs. */
    @Test
    fun goldenReplays() {
        val files = assertNotNull(Original.reference("golden").listFiles { f -> f.name.endsWith(".json") }).sorted()
        assertEquals(16, files.size)
        val statesSeen = mutableSetOf<Int>()
        for (file in files) {
            val replay = Replay(Json.parseToJsonElement(file.readText()).jsonObject)
            val world = replay.world(data)
            var start: Map<String, Int>? = null
            var checked = 0
            replay.play(world) { frame, row ->
                val expected = states(row?.get("state") ?: return@play)
                val moved = progress(world)
                val from = start ?: moved.mapValues { (k, v) -> expected.getValue(k) - v }.also { start = it }
                val actual = snapshot(world) + moved.mapValues { (k, v) -> v + from.getValue(k) }
                val wrong = actual.filter { (k, v) -> expected[k] != v.toShort().toInt() && expected[k] != v }
                if (wrong.isNotEmpty()) fail("${file.name} frame $frame: " + wrong.map { (k, v) -> "$k is $v, not ${expected[k]}" })
                // Whatever else is in the file must be one of the fields left out on purpose.
                val ignored = expected.keys - actual.keys
                val odd = ignored.filterNot { it.endsWith(".t") || it.endsWith(".type") || it.endsWith(".delay") || it.endsWith(".trip") || it.endsWith(".list") }
                assertTrue(odd.isEmpty(), "${file.name} frame $frame: not modelled $odd")
                statesSeen += expected.filterKeys { it.endsWith(".state") }.values
                checked++
            }
            assertEquals(400, checked, file.name)
        }
        println("states seen: ${statesSeen.size}")
    }

    /**
     * Screenshots of the original running in an emulator, all 64,000 pixels.
     * The emulator shows a frame or a few late, so the picture may be any of
     * the last four; picture and status bar are looked up apart.
     *
     * The recorder moved crafts by hand now and then. The original then shows
     * a mixed frame and leaves bits of the old image behind for good, so after
     * a move the pixels around the old place are not compared.
     *
     * Two leftovers are the original's own and are not copied: a carried stone
     * can leave its bottom line behind, and a flyer falling out at the bottom
     * leaves a black strip in the top row.
     */
    @Test
    fun liveScreenshots() {
        val dirs = assertNotNull(Original.reference("live").listFiles { f -> f.isDirectory }).sorted()
        assertEquals(7, dirs.size)
        val problems = dirs.flatMap(::checkLive)
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    private fun checkLive(dir: File): List<String> {
        val replay = Replay(Json.parseToJsonElement(File(dir, "replay.json").readText()).jsonObject)
        val world = replay.world(data)
        val renderer = LevelRenderer(data)
        val hud = Hud(data, replay.players)
        val shown = ArrayDeque<IntArray>()
        val picture = Framebuffer()
        val spoiled = BooleanArray(64_000)
        val problems = mutableListOf<String>()
        var compared = 0
        var skipped = 0
        var unfinished = 0
        var movedAt = -100
        var fullAt = -1
        hud.update(world)
        replay.play(world) { frame, row ->
            renderer.draw(world, picture)
            hud.draw(picture)
            shown.addFirst(IntArray(64_000) { data.palette.argb(picture.pixels[it].toInt() and 0xFF) })
            if (shown.size > 4) shown.removeLast()
            if (world.brightness > World.FULL_BRIGHTNESS) { if (fullAt < 0) fullAt = frame } else fullAt = -1
            row?.get("shot")?.jsonPrimitive?.content?.let { name ->
                // Right after a move, or while the palette still fades in, there is no whole frame to compare.
                if (frame - movedAt <= 3 || frame - fullAt <= 3) {
                    skipped++
                    return@let
                }
                val image = ImageIO.read(File(dir, name))
                val shot = image.getRGB(0, 0, 320, 200, null, 0, 320)
                fun differ(s: IntArray, top: Int, bottom: Int) = (top * 320 until bottom * 320).count { s[it] != shot[it] && !spoiled[it] }
                fun best(top: Int, bottom: Int) = shown.minOf { differ(it, top, bottom) }
                var view = best(0, 192)
                if (view > 0) { // taken while the page was being drawn: all of it is bare background or a recent frame
                    val bare = Framebuffer().apply { drawMap(data, world.level.screen, world.waterRow) }.pixels
                    view = (0 until 192 * 320).count { i ->
                        !spoiled[i] && shot[i] != data.palette.argb(bare[i].toInt() and 0xFF) && shown.none { it[i] == shot[i] }
                    }
                    if (view == 0) unfinished++
                }
                val bar = best(192, 200)
                compared++
                if (view + bar > (STONE_MARKS["${dir.name}/$name"] ?: 0)) problems += "${dir.name}/$name: $view pixels of the picture, $bar of the bar"
            }
            fun spoil(xs: IntRange, ys: IntRange) {
                for (y in ys) for (x in xs) if (x in 0 until 320 && y in 0 until 192) spoiled[y * 320 + x] = true
            }
            row?.get("place")?.jsonArray?.forEach { p ->
                val c = world.crafts[p.jsonArray[0].jsonPrimitive.int]
                movedAt = frame
                spoil((c.x shr 5) - 8..(c.x shr 5) + 40, c.row - 4..c.row + 24)
            }
            for (e in world.enemies) {
                if (e.state == EnemyState.FLYER_FALLS && e.y shr 5 > 180) spoil((e.x shr 5) - 2..(e.x shr 5) + 38, 0..0)
            }
            hud.update(world)
        }
        println("${dir.name}: $compared compared, $skipped skipped, $unfinished half drawn, ${spoiled.count { it }} pixels left out")
        assertTrue(compared > 60, dir.name)
        assertTrue(unfinished <= 3, dir.name)
        return problems
    }

    /** The first look at the drops of a real game must follow from some second of the clock. */
    @Test
    fun rainStartsLikeTheOriginal() {
        val replay = Replay(Json.parseToJsonElement(Original.reference("live/level42-mode1/replay.json").readText()).jsonObject)
        val row = replay.rows.first { "rain" in it }
        val expected = row.getValue("rain").jsonObject.getValue("rain").jsonArray.map { d -> d.jsonArray.map { it.jsonPrimitive.int } }
        val matches = (0..59).filter { second ->
            val world = replay.world(data, second)
            repeat(row.int("frame")) { world.step() }
            val rain = world.rain!!
            expected.indices.all { rain.places[it] == expected[it][0] && rain.shifts[it] == expected[it][1] }
        }
        assertEquals(1, matches.size, "seconds that fit: $matches")
    }

    private companion object {
        /** Screenshots with the line left by a stone, and its pixels. */
        val STONE_MARKS = mapOf("level00-mode1/000196.png" to 14, "level74-mode2/000263.png" to 13)
    }
}
