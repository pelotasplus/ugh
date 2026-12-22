package dev.pelotasplus.ugh.ui

import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.audio.SoundEngine
import dev.pelotasplus.ugh.audio.SoundRenderer
import dev.pelotasplus.ugh.data.Sound
import dev.pelotasplus.ugh.data.SoundId
import java.util.concurrent.locks.ReentrantLock
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

actual fun Speaker(sounds: Map<SoundId, Sound>): Speaker = openLine()?.let { LineSpeaker(sounds, it) } ?: Silence

private fun openLine(): SourceDataLine? = try {
    val format = AudioFormat(RATE.toFloat(), 16, 1, true, false)
    AudioSystem.getSourceDataLine(format).apply {
        open(format, 2 * 5 * CHUNK)
        start()
    }
} catch (e: LineUnavailableException) {
    noSound(e)
} catch (e: IllegalArgumentException) { // no device at all
    noSound(e)
}

private fun noSound(e: Exception): SourceDataLine? {
    System.err.println("No sound: ${e.message}")
    return null
}

private const val RATE = 48_000
private const val CHUNK = RATE / 100 // 10 ms

/** Renders on its own thread; the output's buffer sets the pace. */
private class LineSpeaker(sounds: Map<SoundId, Sound>, private val output: SourceDataLine) : Speaker {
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
        val bytes = ByteArray(2 * CHUNK)
        while (true) {
            val goesOn = lock.withLock {
                while (!isOn && !isClosed) wake.await()
                for (i in 0 until CHUNK) {
                    val sample = (renderer.next() * Short.MAX_VALUE).toInt() * if (isMuted) 0 else 1
                    bytes[2 * i] = sample.toByte()
                    bytes[2 * i + 1] = (sample shr 8).toByte()
                }
                !isClosed
            }
            if (!goesOn) break
            output.write(bytes, 0, bytes.size)
        }
        output.close()
    }
}
