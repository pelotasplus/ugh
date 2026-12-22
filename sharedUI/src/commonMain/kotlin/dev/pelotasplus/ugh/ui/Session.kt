package dev.pelotasplus.ugh.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.rules.Game
import dev.pelotasplus.ugh.rules.Opening
import dev.pelotasplus.ugh.rules.Storage
import kotlin.time.Clock

/** The player's file and the running game. Give it to [App] to go on in another one; then the caller closes it. */
class Session {
    internal var data by mutableStateOf<GameData?>(null)
    private var play: Play? = null

    internal fun play(data: GameData, firstLevel: Int?, opening: Opening, storage: Storage?): Play =
        play ?: Play(data, firstLevel, opening, storage).also { play = it }

    fun close() {
        play?.speaker?.close()
        play = null
    }
}

internal class Play(data: GameData, firstLevel: Int?, opening: Opening, storage: Storage?) {
    val game = Game(
        data, firstLevel, clockSeconds = { (Clock.System.now().epochSeconds % 60).toInt() }, opening = opening,
        storage = storage,
    )
    val speaker = Speaker(data.sounds)
    var isMuted by mutableStateOf(false)
        private set

    fun mute() {
        isMuted = !isMuted
        speaker.isMuted = isMuted
    }
}
