package dev.pelotasplus.ugh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.pelotasplus.ugh.data.ImportException
import dev.pelotasplus.ugh.data.UghImporter
import dev.pelotasplus.ugh.rules.Friends
import dev.pelotasplus.ugh.rules.Opening
import dev.pelotasplus.ugh.rules.Storage

/**
 * [gameFile] is the player's ugh.exe if the platform found it, else [problem] says why not.
 * [pickFile] is for platforms without a data folder: it lets the player choose a file and hands
 * over its bytes, or null if it could not be read. It is not called back when the player cancels.
 * With [friends] two players take two phones, else they share the keyboard.
 * [firstLevel] counts from 0 and skips the menu. [session] is for going on with an earlier App's game.
 */
@Composable
fun App(
    gameFile: ByteArray? = null,
    problem: String? = null,
    pickFile: ((onFile: (ByteArray?) -> Unit) -> Unit)? = null,
    firstLevel: Int? = null,
    session: Session? = null,
    opening: Opening = Opening.PLAYS,
    storage: Storage? = null,
    friends: Friends? = null,
) {
    val current = remember(session) { session ?: Session() }
    DisposableEffect(current) { onDispose { if (session == null) current.close() } }
    var error by remember { mutableStateOf(problem) }

    fun open(file: ByteArray?) {
        try {
            current.data = UghImporter.import(file ?: throw ImportException("The file could not be read."))
        } catch (e: ImportException) {
            error = e.message
        }
    }
    remember(current) { if (current.data == null) gameFile?.let(::open) }

    MaterialTheme(darkColorScheme()) {
        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding(), Alignment.Center) {
            when (val g = current.data) {
                null -> Setup(error, pickFile?.let { pick -> { pick(::open) } })
                else -> GameScreen(g, remember(current, g) { current.play(g, firstLevel?.coerceIn(g.onePlayerLevels.indices), opening, storage, friends) })
            }
        }
    }
}

@Composable
private fun Setup(error: String?, onChoose: (() -> Unit)?) {
    Column(Modifier.padding(24.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Text(
            "You need ugh.exe from your own copy of Ugh! (1992).",
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        onChoose?.let { Button(it) { Text("Choose ugh.exe") } }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
    }
}
