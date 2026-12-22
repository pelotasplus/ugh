@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.ugh.ui

import kotlinx.browser.document
import org.khronos.webgl.Float32Array
import org.khronos.webgl.set
import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.audio.SoundEngine
import dev.pelotasplus.ugh.audio.SoundRenderer
import dev.pelotasplus.ugh.data.Sound
import dev.pelotasplus.ugh.data.SoundId

actual fun Speaker(sounds: Map<SoundId, Sound>): Speaker = WebSpeaker(sounds)

private const val AHEAD = 0.1 // s; a frame that takes longer is heard as a gap
private const val CHUNK = 512

/** Renders in the frame loop, a little ahead, in short pieces that play one after the other. */
private class WebSpeaker(sounds: Map<SoundId, Sound>) : Speaker {
    private val context = AudioContext()
    private val rate = context.sampleRate
    private val renderer = SoundRenderer(SoundEngine(sounds), rate.toInt())
    private var end = 0.0
    private var isClosed = false

    init {
        // Safari starts the sound only inside the page's own event; those of Compose come too late. In the capture
        // phase, before the canvas takes them. Never removed: Kotlin does not promise that this works.
        for (event in listOf("pointerdown", "touchend", "click", "keydown")) document.addEventListener(event, { wake() }, true)
    }

    override var isOn = false
        set(value) {
            field = value
            if (value) context.resume() else context.suspend()
        }

    override var isMuted = false

    override fun post(cues: List<SoundCue>) = cues.forEach(renderer.engine::post)

    override fun onFrame() {
        if (!isOn) return
        end = maxOf(end, context.currentTime)
        while (end < context.currentTime + AHEAD) {
            val buffer = context.createBuffer(1, CHUNK, rate)
            val samples = buffer.getChannelData(0)
            for (i in 0 until CHUNK) {
                val sample = renderer.next()
                samples[i] = if (isMuted) 0f else sample
            }
            context.createBufferSource().run {
                this.buffer = buffer
                connect(context.destination)
                start(end)
            }
            end += CHUNK / rate
        }
    }

    private fun wake() {
        if (isClosed || !isOn || context.state == "running") return
        context.resume()
        // Safari also wants something played.
        context.createBufferSource().run {
            buffer = context.createBuffer(1, 1, rate)
            connect(context.destination)
            start(0.0)
        }
    }

    override fun close() {
        isClosed = true
        context.close()
    }
}

private external class AudioContext : JsAny {
    val sampleRate: Double
    val currentTime: Double
    val state: String
    val destination: JsAny
    fun createBuffer(channels: Int, length: Int, sampleRate: Double): AudioBuffer
    fun createBufferSource(): AudioBufferSourceNode
    fun resume()
    fun suspend()
    fun close()
}

private external interface AudioBuffer : JsAny {
    fun getChannelData(channel: Int): Float32Array
}

private external interface AudioBufferSourceNode : JsAny {
    var buffer: AudioBuffer
    fun connect(destination: JsAny)
    fun start(at: Double)
}
