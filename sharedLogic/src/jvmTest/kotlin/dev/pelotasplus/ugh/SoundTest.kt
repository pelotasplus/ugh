package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.audio.Opl2
import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.audio.SoundEngine
import dev.pelotasplus.ugh.audio.SoundRenderer
import dev.pelotasplus.ugh.data.SoundId
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What comes out at the end. */
class SoundTest {
    private fun renderer(rate: Int = 48_000) = SoundRenderer(SoundEngine(Original.game.sounds), rate)

    private fun SoundRenderer.loudness(samples: Int): Double {
        var sum = 0.0
        repeat(samples) { next().let { v -> sum += v * v } }
        return sqrt(sum / samples)
    }

    @Test
    fun everySoundIsHeardAndNoneClips() {
        for (id in SoundId.entries) {
            val r = renderer()
            r.engine.post(SoundCue.Start(id))
            var peak = 0f
            repeat(48_000 * if (id.isMusic) 110 else 3) { peak = maxOf(peak, abs(r.next())) }
            assertTrue(peak in 0.02f..0.999f, "$id peaks at $peak")
        }
    }

    @Test
    fun fadeOutTakesUnderTwoSecondsAndWhatFollowsWaits() {
        val r = renderer()
        r.engine.post(SoundCue.Start(SoundId.MUSIC_GAME))
        val loud = r.loudness(48_000)
        r.engine.post(SoundCue.FadeOut)
        r.engine.post(SoundCue.Start(SoundId.JINGLE_GET_READY))
        r.loudness(48_000 * 17 / 10)
        val quiet = r.loudness(48_000 / 20)
        assertTrue(quiet < loud / 20, "$loud, then $quiet")
        r.loudness(4_800)
        assertTrue(r.loudness(24_000) > 0.01, "the jingle")
    }

    /** The resampler must keep the music as it is: same level, same pitch at any rate. */
    @Test
    fun sameAtEveryRate() {
        val levels = listOf(Opl2.RATE, 48_000, 44_100, 96_000).map { rate ->
            renderer(rate).run {
                engine.post(SoundCue.Start(SoundId.MUSIC_TITLE))
                loudness(rate * 5)
            }
        }
        for (level in levels) assertEquals(levels[0], level, levels[0] * 0.02)
    }
}
