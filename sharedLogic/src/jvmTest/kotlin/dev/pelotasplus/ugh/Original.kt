package dev.pelotasplus.ugh

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assume.assumeTrue
import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.data.UghImporter
import java.io.File

/** The original game and the reference export; tests are skipped where they are missing. */
object Original {
    private val gameDir = File(System.getProperty("ugh.game.dir").orEmpty())
    private val originalDir = File(System.getProperty("ugh.original.dir").orEmpty())
    private val referenceDir = File(System.getProperty("ugh.reference.dir").orEmpty())

    fun exe() = read(File(gameDir, "ugh-unpacked.exe"))
    fun packedExe() = read(File(originalDir, "ugh.exe"))

    private fun read(file: File): ByteArray {
        assumeTrue("no $file", file.isFile)
        return file.readBytes()
    }

    val game: GameData by lazy { UghImporter.import(exe()) }

    fun reference(name: String): File {
        assumeTrue("no reference export: set ugh.reference.dir in local.properties", File(referenceDir, "levels.json").isFile)
        return File(referenceDir, name)
    }

    fun json(name: String): JsonElement = Json.parseToJsonElement(reference("$name.json").readText())
}
