package dev.pelotasplus.ugh.android

import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.pelotasplus.ugh.data.UghImporter
import dev.pelotasplus.ugh.ui.App
import dev.pelotasplus.ugh.ui.Session
import dev.pelotasplus.ugh.rules.Storage
import java.io.File
import java.io.IOException

class MainActivity : ComponentActivity() {
    private var onFile: (ByteArray?) -> Unit = {}

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { onFile(read(it)) }
    }

    private var onPermission: (Boolean) -> Unit = {}

    private val asker = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        onPermission(answers.isNotEmpty() && answers.values.all { it })
    }

    private val session = Session()

    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (session.back()) return
            isEnabled = false
            onBackPressedDispatcher.onBackPressed()
            isEnabled = true
        }
    }

    private lateinit var friends: NearbyFriends

    private fun permit(permissions: List<String>, onAnswer: (Boolean) -> Unit) {
        if (permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) return onAnswer(true)
        onPermission = onAnswer
        asker.launch(permissions.toTypedArray())
    }

    private fun keepScreenOn(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
        onBackPressedDispatcher.addCallback(this, back)
        friends = NearbyFriends(applicationContext, ::permit, ::keepScreenOn)
        val gameFile = UghImporter.FILE_NAMES.firstNotNullOfOrNull(::bundled)
        setContent {
            App(gameFile, session = session, storage = storage, friends = friends, pickFile = { callback ->
                onFile = callback
                picker.launch(arrayOf("*/*"))
            })
        }
    }

    override fun onDestroy() {
        friends.stop()
        session.close()
        super.onDestroy()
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
