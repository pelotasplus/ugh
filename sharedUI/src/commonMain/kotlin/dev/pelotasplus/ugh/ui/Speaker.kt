package dev.pelotasplus.ugh.ui

import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.data.Sound
import dev.pelotasplus.ugh.data.SoundId

/** The device's sound output. Without one, or if it fails, the game is silent. */
interface Speaker {
    /** False until first set: nothing plays and the sounds stand still. */
    var isOn: Boolean

    /** The sounds go on unheard. */
    var isMuted: Boolean

    fun post(cues: List<SoundCue>)

    /** Called every frame. */
    fun onFrame() {}

    /** Called inside a key or click handler; browsers allow sound only from there. */
    fun onUserAction() {}

    fun close()
}

expect fun Speaker(sounds: Map<SoundId, Sound>): Speaker

internal object Silence : Speaker {
    override var isOn = false
    override var isMuted = false
    override fun post(cues: List<SoundCue>) = Unit
    override fun close() = Unit
}
