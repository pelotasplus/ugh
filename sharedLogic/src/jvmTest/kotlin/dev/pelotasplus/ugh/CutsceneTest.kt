package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.data.CutsceneId
import dev.pelotasplus.ugh.render.CutsceneRenderer
import dev.pelotasplus.ugh.render.Framebuffer
import dev.pelotasplus.ugh.rules.CutscenePlayer
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CutsceneTest {
    /** Made by ../tools/scenes.py golden, whose player matches the running original. */
    @Test
    fun everyActorAndPictureIsTheOriginals() {
        val reference = Original.json("cutscene-frames").jsonObject
        for (id in CutsceneId.entries) {
            val scene = reference.getValue(id.name.lowercase()).jsonObject
            val pictures = scene.getValue("pictures").jsonObject
            val player = CutscenePlayer(Original.game.cutscenes.getValue(id))
            val renderer = CutsceneRenderer(Original.game, player)
            val frames = scene.getValue("frames").jsonArray
            for ((i, frame) in frames.withIndex()) {
                assertEquals(
                    frame.jsonArray.map { a -> a.jsonArray.map { it.jsonPrimitive.int } },
                    player.actors.map { listOf(it.sprite, it.x, it.y) }, "$id, frame ${i + 1}",
                )
                pictures["${i + 1}"]?.let { sha1 ->
                    val out = Framebuffer()
                    renderer.draw(out)
                    val water = player.cutscene.waterRow
                    if (water < 192) out.pixels.fill(0, water * 320, water * 320 + 320)
                    assertEquals(sha1.jsonPrimitive.content, sha1(out.pixels.copyOf(192 * 320)), "$id, picture ${i + 1}")
                }
                assertEquals(i == frames.lastIndex, player.isOver, "$id, end at ${i + 1}")
                player.step()
            }
            println("$id: ${frames.size} frames, ${pictures.size} pictures")
        }
    }

    @Test
    fun fadesInAndOut() {
        val player = CutscenePlayer(Original.game.cutscenes.getValue(CutsceneId.TITLE))
        for (i in 0..64) {
            player.step()
            assertEquals(4 * i, player.brightness)
        }
        repeat(100) { player.step() }
        assertEquals(256, player.brightness)
        player.leave()
        for (i in 64 downTo 0) {
            assertFalse(player.isDark)
            player.step()
            assertEquals(4 * i, player.brightness)
        }
        assertTrue(player.isDark)
    }

    private fun sha1(bytes: ByteArray) = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
}
