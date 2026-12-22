package dev.pelotasplus.ugh.render

import dev.pelotasplus.ugh.data.CutsceneStep
import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.rules.CutscenePlayer

/** Call [draw] once after each step. */
class CutsceneRenderer(private val data: GameData, private val player: CutscenePlayer) {
    private val cutscene = player.cutscene
    private val scene = Framebuffer(320, SCENE_HEIGHT)
    private val background = Framebuffer(320, SCENE_HEIGHT).apply {
        drawMap(data, cutscene.screen, cutscene.waterRow)
        if (cutscene.hasTitle) drawTitle(data, cutscene.waterRow)
    }
    private val waterLine = WaterLine(data)

    fun draw(out: Framebuffer) {
        background.pixels.copyInto(scene.pixels)
        waterLine.draw(scene, cutscene.waterRow)
        for (a in player.actors) if (a.sprite != CutsceneStep.HIDDEN) {
            scene.draw(data.sprites[a.sprite], a.x shr 5, a.y shr 5, cutscene.waterRow)
        }
        scene.pixels.copyInto(out.pixels)
    }
}
