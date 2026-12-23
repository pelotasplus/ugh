package dev.pelotasplus.ugh.desktop

import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.pelotasplus.ugh.data.UghImporter
import dev.pelotasplus.ugh.ui.App
import dev.pelotasplus.ugh.rules.Storage
import java.io.File
import java.io.IOException
import javax.imageio.ImageIO

fun main(args: Array<String>) {
    // In the menu of macOS, else "MainKt" when Gradle starts it. Before anything of AWT.
    System.setProperty("apple.awt.application.name", "Ugh!")
    val dir = File(dataDirArg(args)).absoluteFile.normalize()
    val level = levelArg(args)
    val exe = findExe(dir)
    val bytes = exe?.let(::read)
    val problem = when {
        exe == null -> "It is not in $dir.\nPut it there, or start with --data-dir DIR."
        bytes == null -> "Cannot read $exe."
        else -> null
    }
    val storage = FileStorage(File(System.getProperty("user.home"), ".ugh"))
    // macOS takes the one in build.gradle.kts.
    val icon = ImageIO.read(FileStorage::class.java.getResource("/icon.png")).toPainter()
    application {
        Window(::exitApplication, rememberWindowState(size = DpSize(960.dp, 780.dp)), title = "Ugh!", icon = icon) {
            App(bytes, problem, firstLevel = level?.minus(1), storage = storage)
        }
    }
}

/** `--data-dir PATH` or `--data-dir=PATH`; default `./game-data`. */
internal fun dataDirArg(args: Array<String>): String {
    val path = option(args, "--data-dir") ?: return "./game-data"
    require(path.isNotBlank()) { "--data-dir needs a path" }
    return path
}

/** `--level N`: start right at one-player level 1..69, without the menu. */
internal fun levelArg(args: Array<String>): Int? {
    val level = option(args, "--level") ?: return null
    return requireNotNull(level.toIntOrNull()?.takeIf { it in 1..69 }) { "--level needs a number from 1 to 69" }
}

/** Its value, "" if that is missing, or null without the option. */
private fun option(args: Array<String>, name: String): String? {
    val i = args.indexOf(name)
    return if (i >= 0) args.getOrNull(i + 1).orEmpty() else args.firstOrNull { it.startsWith("$name=") }?.substringAfter('=')
}

/** In upper or lower case: DOS copies come in both. */
internal fun findExe(dir: File): File? {
    val files = dir.listFiles().orEmpty().filter { it.isFile }
    return UghImporter.FILE_NAMES.firstNotNullOfOrNull { name -> files.find { it.name.equals(name, ignoreCase = true) } }
}

internal class FileStorage(private val dir: File) : Storage {
    override fun load(name: String): String? = try {
        file(name).takeIf { it.isFile }?.readText()
    } catch (_: IOException) {
        null
    }

    override fun save(name: String, text: String) {
        try {
            dir.mkdirs()
            file(name).writeText(text)
        } catch (_: IOException) {
        }
    }

    private fun file(name: String) = File(dir, "$name.txt")
}

private fun read(file: File): ByteArray? = try {
    file.readBytes()
} catch (_: IOException) {
    null
}
