package dev.pelotasplus.ugh.rules

import dev.pelotasplus.ugh.data.LevelEnemy
import dev.pelotasplus.ugh.data.Sided
import dev.pelotasplus.ugh.data.SoundId
import dev.pelotasplus.ugh.rules.EnemyState.*
import kotlin.math.abs

private const val OUT_FRAMES = 350

internal fun World.enter(e: Enemy) = when (e.kind) {
    is LevelEnemy.Flyer -> flyAway(e, e.kind)
    is LevelEnemy.Charger -> startWalking(e)
    is LevelEnemy.Blower -> startBlowing(e)
    is LevelEnemy.Tree -> {
        e.restart()
        e.state = TREE_STANDS
    }
}

internal fun World.stepEnemy(e: Enemy) = when (e.kind) {
    is LevelEnemy.Flyer -> stepFlyer(e, e.kind)
    is LevelEnemy.Charger -> stepCharger(e)
    is LevelEnemy.Blower -> stepBlower(e)
    is LevelEnemy.Tree -> stepTree(e, e.kind)
}

// ---- flyer

private fun flyAway(e: Enemy, kind: LevelEnemy.Flyer) {
    e.restart()
    e.sprite = -1
    e.timer = kind.waitFrames
    e.state = FLYER_AWAY
}

private fun World.stepFlyer(e: Enemy, kind: LevelEnemy.Flyer) {
    when (e.state) {
        FLYER_AWAY -> if (--e.timer == 0) {
            e.timer = 70
            e.state = FLYER_CRIES
            play(SoundId.FLYER_WARNING)
        }
        FLYER_CRIES -> if (--e.timer == 0) flyIn(e)
        FLYER_FLIES -> fly(e, kind)
        else -> { // shot down
            val x = e.x + e.speed
            if (x !in -0x3FF until World.RIGHT) return flyAway(e, kind)
            e.x = x
            if (e.timer < 40) e.timer++
            if (e.timer + e.y >= World.BOTTOM) return flyAway(e, kind)
            e.y += e.timer
        }
    }
}

/** From the side farther from its target, on the target's height. */
private fun World.flyIn(e: Enemy) {
    e.target = e.target xor 1
    if (e.target >= players) e.target = 0
    val c = crafts[e.target]
    val left = c.x < 160 * 32
    e.speed = if (left) -abs(e.speed) else abs(e.speed)
    e.x = if (left) 319 * 32 else -31 * 32
    e.y = maxOf(minOf(c.y + 0x340, waterLevel) - 0x340, -0x80)
    e.state = FLYER_FLIES
    play(SoundId.FLYER_WINGS)
}

private fun World.fly(e: Enemy, kind: LevelEnemy.Flyer) {
    val x = e.x + e.speed
    if (x !in -0x3FF until World.RIGHT) {
        stop(SoundId.FLYER_WINGS)
        return flyAway(e, kind)
    }
    e.x = x
    val left = e.speed < 0
    if (!e.loop(data.animations.flyer.side(!left), 4)) return // contact only every 4th frame
    val stone = stoneHitting(e)
    if (stone != null) {
        bounceOff(stone)
        score += data.constants.flyerPoints
        stop(SoundId.FLYER_WINGS)
        e.sprite = data.animations.flyerShot.side(!left)[0]
        e.timer = 0
        e.state = FLYER_FALLS
        return
    }
    if (touching(e.x, e.y, 16, 11, 8, 8)?.index == e.target) endAttempt()
}

private fun Sided.side(right: Boolean) = if (right) this.right else left

// ---- charger

private fun startWalking(e: Enemy) {
    e.restart()
    e.state = CHARGER_WALKS
}

private fun World.prey(e: Enemy) = crafts.firstOrNull { it.landed == e.platform }

private fun face(e: Enemy, c: Craft) {
    e.facesRight = e.x < c.x
    e.speed = if (e.facesRight) abs(e.speed) else -abs(e.speed)
}

private fun World.chargerIsHit(e: Enemy): Boolean {
    val stone = stoneHitting(e) ?: return false
    bounceOff(stone)
    score += data.constants.chargerPoints
    e.timer = OUT_FRAMES
    e.restart()
    e.state = CHARGER_OUT
    return true
}

private fun World.stepCharger(e: Enemy) {
    val pictures = data.animations.charger
    when (e.state) {
        CHARGER_WALKS -> {
            if (--e.frameTimer == 0) {
                val p = platforms[e.platform].place
                e.x += e.speed
                if (e.x shr 5 < p.x1 || (e.x shr 5) + 32 >= p.x2) {
                    e.speed = -e.speed
                    e.facesRight = !e.facesRight
                }
                e.frameTimer = 1
                e.loop(pictures.walk.side(e.facesRight), 4)
            }
            if (prey(e) != null) {
                e.restart()
                e.timer = 140
                e.state = CHARGER_SNORTS
            } else {
                chargerIsHit(e)
            }
        }
        CHARGER_SNORTS -> {
            if (--e.timer == 0) {
                e.restart()
                e.state = CHARGER_CHARGES
                return
            }
            e.loop(pictures.snort.side(e.facesRight), 5)
            if (chargerIsHit(e)) return
            prey(e)?.let { face(e, it) } ?: startWalking(e)
        }
        CHARGER_CHARGES -> charge(e)
        CHARGER_STOPS -> {
            var done = false
            e.animate(pictures.stop.side(e.facesRight), 4) { done = true }
            if (done) startWalking(e) else chargerIsHit(e)
        }
        else -> if (--e.timer == 0) startWalking(e) else e.loop(pictures.out.side(e.facesRight), 4)
    }
}

private fun World.charge(e: Enemy) {
    e.loop(data.animations.charger.charge.side(e.facesRight), 4)
    if (chargerIsHit(e)) return
    val prey = prey(e)
    if (prey != null) {
        face(e, prey)
        e.timer += if (e.facesRight) 1 else -1
        val speed = e.speed + e.timer
        e.x += speed
        val c = touching(e.x, e.y, 16, 22, 8, 8) ?: return
        c.y -= 32 // its pixel row stays
        c.speedX = (speed shl 5).toShort().toInt()
        c.speedY = (speed shl 4).toShort().toInt()
        c.landed = -1
    }
    e.restart()
    e.state = CHARGER_STOPS
}

// ---- blower

private fun startBlowing(e: Enemy) {
    e.restart()
    e.state = BLOWER_BLOWS
}

private fun World.stepBlower(e: Enemy) {
    if (e.state == BLOWER_OUT) {
        if (--e.timer == 0) startBlowing(e)
        return
    }
    if (e.loop(data.animations.blower, 15) && e.frame == 3) play(SoundId.BLOWER)
    for (c in crafts) {
        if (c.y in e.y - 0x100..e.y + 0x1A0 && c.x in e.x - 0xE40..e.x) c.speedX += if (e.frame < 3) 41 else -41
    }
    val stone = stoneHitting(e) ?: return
    stone.speedY = -stone.speedY
    score += data.constants.blowerPoints
    e.timer = OUT_FRAMES
    e.sprite = data.animations.blowerOut[0]
    e.state = BLOWER_OUT
}

// ---- tree

private fun World.stepTree(e: Enemy, kind: LevelEnemy.Tree) {
    when (e.state) {
        TREE_STANDS -> {
            if (!e.loop(data.animations.tree, 6)) return
            val stone = stoneHitting(e) ?: return
            bounceOff(stone)
            stone.speedY = stone.speedY shr 1
            e.sprite = data.animations.treeHit[0]
            e.timer = 210
            e.state = TREE_SHAKEN
            launch(kind.items[e.nextItem++], stone.x, stone.y, stone.delay, -stone.speedY shr 2)
            play(SoundId.ITEM)
        }
        TREE_SHAKEN -> if (--e.timer == 0) e.state = if (e.nextItem == kind.items.size) TREE_BARE else TREE_STANDS
        else -> Unit
    }
}
