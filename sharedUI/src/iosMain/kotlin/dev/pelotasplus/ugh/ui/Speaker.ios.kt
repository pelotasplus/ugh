package dev.pelotasplus.ugh.ui

import dev.pelotasplus.ugh.data.Sound
import dev.pelotasplus.ugh.data.SoundId

// TODO: AVAudioEngine, once there is an iOS app to hear it in.
actual fun Speaker(sounds: Map<SoundId, Sound>): Speaker = Silence
