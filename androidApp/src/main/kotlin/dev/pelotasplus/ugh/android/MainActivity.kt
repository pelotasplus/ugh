package dev.pelotasplus.ugh.android

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.pelotasplus.ugh.data.UghImporter
import dev.pelotasplus.ugh.ui.App
import dev.pelotasplus.ugh.rules.Storage
import java.io.File
import java.io.IOException

class MainActivity : ComponentActivity() {
    private var onFile: (ByteArray?) -> Unit = {}

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { onFile(read(it)) }
    }

    private val storage = object : Storage {
        private fun file(name: String) = File(filesDir, "$name.txt")

        override fun load(name: String): String? = try {
            file(name).takeIf { it.isFile }?.readText()
        } catch (_: IOException) {
            null
        }

        override fun save(name: String, text: String) {
            try {
                file(name).writeText(text)
            } catch (_: IOException) {
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Thumbs rest where the navigation bar is; a swipe from the edge still brings it back.
        WindowCompat.getInsetsController(window, window.decorView).run {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        val gameFile = UghImporter.FILE_NAMES.firstNotNullOfOrNull(::bundled)
        setContent {
            App(gameFile, storage = storage, pickFile = { callback ->
                onFile = callback
                picker.launch(arrayOf("*/*"))
            })
        }
    }

    /** Only debug builds have it, see build.gradle.kts. */
    private fun bundled(name: String): ByteArray? = try {
        assets.open(name).use { it.readBytes() }
    } catch (_: IOException) {
        null
    }

    private fun read(uri: Uri): ByteArray? = try {
        contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}
