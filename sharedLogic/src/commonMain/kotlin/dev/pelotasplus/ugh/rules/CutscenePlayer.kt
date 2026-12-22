package dev.pelotasplus.ugh.rules

import dev.pelotasplus.ugh.data.Cutscene
import dev.pelotasplus.ugh.data.CutsceneActor
import dev.pelotasplus.ugh.data.CutsceneSpecial
import dev.pelotasplus.ugh.data.CutsceneStep

/** Runs the scripts of a [cutscene], one [step] a frame. The first frame is there from the start. */
class CutscenePlayer(val cutscene: Cutscene) {
    val actors = cutscene.actors.map(::Actor)

    /** The scene now fades out, but the actors go on. */
    var isOver = false
        private set

    private var fade = FADE
    private var level = 0

    /** 0..256. */
    var brightness = 0
        private set

    val isDark get() = level < 0

    init {
        moveActors()
    }

    fun step() {
        if (isDark) return
        if (level <= World.FULL_BRIGHTNESS) {
            brightness = level
            level += fade
        }
        moveActors()
        if (isOver) leave()
    }

    fun leave() {
        isOver = true
        if (fade < 0) return
        fade = -FADE
        level -= FADE
    }

    private fun moveActors() {
        for (actor in actors) if (actor.step() && actor.endsScene) {
            // The original takes this step besides that of [leave].
            isOver = true
            fade = -FADE
            level -= FADE
        }
        if (actors.all { it.isDone }) isOver = true
    }

    class Actor internal constructor(private val actor: CutsceneActor) {
        /** In 1/32 px. */
        var x = actor.x * 32
            private set
        var y = actor.y * 32
            private set
        var sprite = CutsceneStep.HIDDEN
            private set
        internal var isDone = false
            private set
        internal val endsScene get() = actor.special == CutsceneSpecial.ENDS_SCENE_WHEN_HIDDEN && sprite == CutsceneStep.HIDDEN

        private var at = 0
        private var wait = 1
        private var loopStart = 0
        private var loops = 0

        /** Whether it took a step of its script. */
        internal fun step(): Boolean {
            if (isDone || --wait > 0) return false
            wait = actor.framesPerStep
            while (at < actor.script.size) when (val s = actor.script[at++]) {
                is CutsceneStep.Show -> {
                    sprite = s.sprite
                    x += s.dx * 4
                    y += s.dy * 4
                    return true
                }
                is CutsceneStep.Repeat -> {
                    loops = s.times
                    loopStart = at
                }
                CutsceneStep.EndRepeat -> if (--loops > 0) at = loopStart
            }
            isDone = true
            return false
        }
    }

    private companion object {
        const val FADE = 4
    }
}
