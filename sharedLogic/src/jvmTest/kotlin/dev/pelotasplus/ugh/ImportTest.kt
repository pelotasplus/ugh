package dev.pelotasplus.ugh

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import dev.pelotasplus.ugh.data.ImportException
import dev.pelotasplus.ugh.data.Pklite
import dev.pelotasplus.ugh.data.SoundId
import dev.pelotasplus.ugh.data.UghImporter
import dev.pelotasplus.ugh.data.sha1
import dev.pelotasplus.ugh.render.Framebuffer
import dev.pelotasplus.ugh.render.Palette
import dev.pelotasplus.ugh.render.drawMap
import dev.pelotasplus.ugh.render.drawTextScreen
import java.awt.image.BufferedImage
import java.awt.image.DataBufferByte
import java.awt.image.IndexColorModel
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The importer against the reference export made by ../tools/export.py. */
class ImportTest {
    private val game get() = Original.game

    @Test
    fun packedAndUnpackedAreTheSameProgram() {
        val unpacked = Original.exe()
        val packed = Original.packedExe()
        assertContentEquals(unpacked.copyOfRange(0xA00, unpacked.size), Pklite.unpack(packed))
        UghImporter.import(packed)
    }

    @Test
    fun oneChangedByteIsRejected() {
        val file = Original.exe()
        file[300_000]++
        assertFailsWith<ImportException> { UghImporter.import(file) }
    }

    @Test
    fun sprites() {
        val index = Original.json("sprites").jsonArray
        assertEquals(662, game.sprites.size)
        assertEquals(index.size, game.sprites.size)
        game.sprites.forEachIndexed { i, sprite ->
            val image = png(Original.reference("sprites/%03x.png".format(i)))
            assertEquals(image.width to image.height, sprite.width to sprite.height, "sprite %03x".format(i))
            assertContentEquals(image.indices(), sprite.pixels, "sprite %03x".format(i))
        }
    }

    @Test
    fun pictures() {
        val index = Original.json("pictures").jsonArray
        assertEquals(index.size, game.pictures.size)
        index.zip(game.pictures).forEach { (entry, picture) ->
            val name = entry.jsonObject.getValue("file").jsonPrimitive.content
            val image = png(Original.reference(name))
            assertContentEquals(image.indices(), picture.pixels, name)
            assertPalette(image, picture.palette, 256, name)
            same(entry.jsonObject.getValue("hold_frames"), json(picture.holdFrames), name)
        }
    }

    @Test
    fun palette() {
        same(Original.json("palette").jsonObject.getValue("rgb6"), json(game.palette.rgb6.toList().chunked(3)), "palette")
        assertPalette(png(Original.reference("sprites/000.png")), game.palette, 256, "sprites", used = 0xD9)
        for (i in 0xD9..0xFF) assertEquals(0, game.palette.argb(i) and 0xFFFFFF) // the original never sets them
    }

    @Test
    fun levels() {
        val mine = game.onePlayerLevels.mapIndexed { i, l -> levelJson(l, i, "one player") } +
            game.teamLevels.mapIndexed { i, l -> levelJson(l, i, "team") }
        assertEquals(150, mine.size)
        same(Original.json("levels"), JsonArray(mine), "levels")
    }

    @Test
    fun tables() {
        same(Original.json("maps"), json(game.maps), "maps")
        same(Original.json("water-line"), json(game.waterLine), "water-line")
        same(Original.json("cavemen"), cavemenJson(game), "cavemen")
        same(Original.json("items"), itemsJson(game), "items")
        same(Original.json("screens"), textsJson(game), "screens")
        same(Original.json("highscores"), json(game.highScores.map { mapOf("name" to it.name, "score" to it.score) }), "highscores")
        // The two lists the game itself never uses are not imported.
        same(JsonObject(Original.json("animations").jsonObject.filterKeys { "UNUSED" !in it }), animationsJson(game), "animations")
        val c = game.constants
        same(
            JsonObject(Original.json("constants").jsonObject - "fuel"), // a rule, not a table
            json(
                mapOf(
                    "crash_impact" to c.crashImpact, "multiplier_cap" to c.multiplierCap, "rng_seed" to c.rngSeed,
                    "points" to mapOf("flyer" to c.flyerPoints, "charger" to c.chargerPoints, "blower" to c.blowerPoints),
                ),
            ),
            "constants",
        )
    }

    @Test
    fun cutscenes() {
        // "frames" is the played length, not part of the data.
        val reference = Original.json("cutscenes").jsonObject.mapValues { JsonObject(it.value.jsonObject - "frames") }
        same(JsonObject(reference), cutscenesJson(game), "cutscenes")
    }

    @Test
    fun sounds() {
        val index = Original.json("sound").jsonObject
        assertEquals(index.keys, SoundId.entries.map { it.file }.toSet())
        for ((id, sound) in game.sounds) {
            val silent = setOf("nop", "meta", "end")
            val events = Original.json("sound/${id.file}").jsonArray.filter { it.jsonArray[0].jsonPrimitive.content !in silent }
            same(JsonArray(events), eventsJson(sound), id.file)
            same(
                index.getValue(id.file),
                json(mapOf("channels" to sound.channels, "master" to id.masterVolume, "loops" to id.loops)),
                id.file,
            )
        }
    }

    /** Hashes of sprites.background() and screens.draw() from ../tools, all levels and screens in a row. */
    @Test
    fun drawnScreens() {
        val backgrounds = (game.onePlayerLevels + game.teamLevels).map { level ->
            Framebuffer(320, 192).apply { drawMap(game, level.screen, level.waterLevel shr 5) }.pixels
        }
        assertEquals("bf13ce93edcfbc17877d3b3ed41f98a2170da4dc", sha1(backgrounds.reduce(ByteArray::plus)))
        val texts = textScreens(game).values.map { s -> Framebuffer().apply { drawTextScreen(game, s) }.pixels }
        assertEquals(14, texts.size)
        assertEquals("b79bfaa92d7110c6e795da12a925954b902fb1ac", sha1(texts.reduce(ByteArray::plus)))
    }

    private fun png(file: File): BufferedImage = ImageIO.read(file)

    private fun BufferedImage.indices(): ByteArray {
        check(colorModel is IndexColorModel && sampleModel.numBands == 1)
        return (raster.dataBuffer as DataBufferByte).data
    }

    private fun assertPalette(image: BufferedImage, palette: Palette, colors: Int, name: String, used: Int = colors) {
        val model = image.colorModel as IndexColorModel
        assertEquals(colors, model.mapSize, name)
        for (i in 0 until used) assertEquals(model.getRGB(i) and 0xFFFFFF, palette.argb(i) and 0xFFFFFF, "$name colour $i")
    }

    /** Names the first difference instead of printing two whole tables. */
    private fun same(expected: JsonElement, actual: JsonElement, path: String) {
        when {
            expected is JsonObject && actual is JsonObject -> {
                assertEquals(expected.keys, actual.keys, path)
                for ((k, v) in expected) same(v, actual.getValue(k), "$path.$k")
            }
            expected is JsonArray && actual is JsonArray -> {
                assertEquals(expected.size, actual.size, "$path size")
                expected.forEachIndexed { i, v -> same(v, actual[i], "$path[$i]") }
            }
            else -> assertEquals(expected, actual, path)
        }
    }
}
