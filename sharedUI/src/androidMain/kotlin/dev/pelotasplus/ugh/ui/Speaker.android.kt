package dev.pelotasplus.ugh.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.audio.SoundEngine
import dev.pelotasplus.ugh.audio.SoundRenderer
import dev.pelotasplus.ugh.data.Sound
import dev.pelotasplus.ugh.data.SoundId
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

actual fun Speaker(sounds: Map<SoundId, Sound>): Speaker = openTrack()?.let { TrackSpeaker(sounds, it) } ?: Silence

private fun openTrack(): AudioTrack? = try {
    val smallest = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
    AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setSampleRate(RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
        )
        .setBufferSizeInBytes(maxOf(smallest, 2 * 5 * CHUNK))
        .build()
        .apply { play() }
} catch (e: UnsupportedOperationException) {
    noSound(e)
} catch (e: IllegalStateException) {
    noSound(e)
}

private fun noSound(e: Exception): AudioTrack? {
    Log.w("Ugh", "No sound", e)
    return null
}

private const val RATE = 48_000
private const val CHUNK = RATE / 100 // 10 ms

/** Renders on its own thread; the output's buffer sets the pace. */
private class TrackSpeaker(sounds: Map<SoundId, Sound>, private val output: AudioTrack) : Speaker {
    private val lock = ReentrantLock()
    private val wake = lock.newCondition()
    private val renderer = SoundRenderer(SoundEngine(sounds), RATE)
    private var isClosed = false

    override var isOn = false
        set(value) = lock.withLock {
            field = value
            wake.signal()
        }

    @Volatile
    override var isMuted = false

    init {
        thread(name = "sound", isDaemon = true) { run() }
    }

    override fun post(cues: List<SoundCue>) = lock.withLock { cues.forEach(renderer.engine::post) }

    override fun close() = lock.withLock {
        isClosed = true
        wake.signal()
    }

    private fun run() {
        val samples = ShortArray(CHUNK)
        while (true) {
            val goesOn = lock.withLock {
                while (!isOn && !isClosed) wake.await()
                for (i in 0 until CHUNK) {
                    val sample = (renderer.next() * Short.MAX_VALUE).toInt()
                    samples[i] = if (isMuted) 0 else sample.toShort()
                }
                !isClosed
            }
            if (!goesOn || output.write(samples, 0, CHUNK) < 0) break
        }
        output.release()
    }
}
