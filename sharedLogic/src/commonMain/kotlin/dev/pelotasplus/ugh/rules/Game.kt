package dev.pelotasplus.ugh.rules

import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.data.CutsceneId
import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.data.SoundId
import dev.pelotasplus.ugh.data.TextLine
import dev.pelotasplus.ugh.data.TextScreen
import dev.pelotasplus.ugh.data.Texts
import dev.pelotasplus.ugh.render.CutsceneRenderer
import dev.pelotasplus.ugh.render.Framebuffer
import dev.pelotasplus.ugh.render.Hud
import dev.pelotasplus.ugh.render.LevelRenderer
import dev.pelotasplus.ugh.render.SCENE_HEIGHT
import dev.pelotasplus.ugh.render.drawTextScreen

/** What the player did since the last step. */
class Input(
    /** By player. */
    val keys: List<Keys> = emptyList(),
    /** Any key went down, or a click or touch. */
    val anyKey: Boolean = false,
    val quit: Boolean = false,
    val pause: Boolean = false,
    /** F1.. as 1.. */
    val function: Int? = null,
    /** Letters and digits, [ENTER] and [BACKSPACE]. */
    val typed: List<Char> = emptyList(),
    /** Where the picture was clicked or touched, in its pixels. */
    val tap: Pair<Int, Int>? = null,
) {
    companion object {
        const val ENTER = '\n'
        const val BACKSPACE = '\b'
    }
}

/** What comes before the first menu: nothing, or the four pictures. [WAITS] holds the last one for the player. */
enum class Opening { NONE, PLAYS, WAITS }

/**
 * From the menu through the levels to "bad luck", and again. Call [step]
 * [STEPS_PER_SECOND] times a second, play its [sounds], then show [picture] in [palette] at [brightness].
 *
 * With [firstLevel] the first game starts right there, without an [opening].
 *
 * [storage] keeps the high scores and the menu's settings.
 */
class Game(
    private val data: GameData,
    firstLevel: Int? = null,
    private val classic: Boolean = false,
    private val clockSeconds: () -> Int = { 0 },
    private val opening: Opening = Opening.NONE,
    private val storage: Storage? = null,
) {
    val picture = Framebuffer()

    /** Rows of [picture] in use, from the top: only a level's status line and the opening need the last ones. */
    val rows: Int get() = if (scene is Play || scene is Boot) picture.height else SCENE_HEIGHT

    /** The pictures of the opening have their own. */
    var palette = data.palette
        private set

    /** 0..256. */
    var brightness = 0
        private set
    var isPaused = false
        private set

    /** What the last [step] wants to be heard. The music goes on during a pause. */
    val sounds: List<SoundCue> get() = cues
    private val cues = mutableListOf<SoundCue>()

    private var highScores = storage?.load(HIGH_SCORES)?.let { HighScores.parse(it, data.highScores.size) } ?: HighScores(data.highScores)
        set(value) {
            field = value
            storage?.save(HIGH_SCORES, value.toText())
        }
    private var settings = storage?.load(SETTINGS)?.let(Settings::parse) ?: Settings()
        set(value) {
            if (field == value) return
            field = value
            storage?.save(SETTINGS, value.toText())
        }
    val players get() = settings.players
    private var password = ""

    private val levels get() = if (players == 2) data.teamLevels else data.onePlayerLevels
    private val renderer = LevelRenderer(data)
    private var level = firstLevel ?: 0

    /** The furthest one, to go on from; 0 for none. */
    private val reached get() = settings.reached[players - 1].coerceAtMost(levels.lastIndex)
    private var lastWaterRow = STORY_WATER_ROW
    private var hasPlayer = false // did anything during the opening

    /** Escape does not count: browsers still allow no sound after it. */
    private val needsPlayer get() = opening == Opening.WAITS && !hasPlayer
    private var scene: Scene = when {
        firstLevel != null -> getReady()
        opening != Opening.NONE -> Boot(0)
        else -> Menu(withMusic = true)
    }

    fun step(input: Input) {
        cues.clear()
        if (scene is Play && input.pause) isPaused = !isPaused
        if (input.quit) isPaused = false
        if (isPaused) return
        scene.step(input)
        brightness = scene.brightness.coerceIn(0, World.FULL_BRIGHTNESS)
        scene.next()?.let { scene = it }
    }

    /** The world being played, if any. */
    val world: World? get() = (scene as? Play)?.world

    /** The menu waits for a password, or the high scores for a name. */
    val isTyping: Boolean get() = (scene as? Menu)?.isTyping == true || isTypingName

    /** Only a name can have spaces. */
    val isTypingName: Boolean get() = (scene as? NameEntry)?.isTyping == true

    /** The title picture stays until the player does something. */
    val isWaiting: Boolean get() = (scene as? Boot)?.isWaiting == true

    private interface Scene {
        val brightness: Int
        fun step(input: Input)

        /** The scene to go on with, or null while this one lasts. */
        fun next(): Scene?
    }

    /** Boot picture [number]: a key goes on to the next, giving up skips them all. They have no sound. */
    private inner class Boot(private val number: Int) : Scene {
        override var brightness = 0
        private val shown = data.pictures[number]
        private var held = 0
        private var leaving = false
        private var skipping = false
        private val isLast = number == data.pictures.lastIndex
        private val isHeld = isLast && needsPlayer
        val isWaiting get() = isHeld && !leaving && brightness == World.FULL_BRIGHTNESS

        init {
            shown.pixels.copyInto(picture.pixels)
            palette = shown.palette
        }

        override fun step(input: Input) {
            if (input.quit) {
                if (!isHeld) skipping = true
            } else if (input.anyKey) {
                hasPlayer = true
            }
            if (skipping || input.anyKey && !input.quit) leaving = true
            if (leaving) brightness -= TEXT_FADE
            else if (brightness < World.FULL_BRIGHTNESS) brightness += TEXT_FADE
            else if (++held >= shown.holdFrames && !isHeld) leaving = true
        }

        override fun next(): Scene? = when {
            !leaving || brightness > 0 -> null
            skipping && needsPlayer -> Boot(data.pictures.lastIndex)
            skipping || isLast -> {
                picture.clear()
                palette = data.palette
                title()
            }
            else -> Boot(number + 1)
        }
    }

    /** The player can end it early and goes to [onKey]. */
    private inner class Cut(
        id: CutsceneId,
        private val music: SoundId? = null,
        private val onKey: (() -> Scene)? = null,
        private val then: () -> Scene,
    ) : Scene {
        private val player = CutscenePlayer(data.cutscenes.getValue(id))
        private val renderer = CutsceneRenderer(data, player)
        private var hasStarted = false
        private var isSkipped = false
        override val brightness get() = player.brightness

        init {
            picture.clear()
        }

        override fun step(input: Input) {
            if (!hasStarted) music?.let { cues += SoundCue.Start(it) }
            hasStarted = true
            player.step()
            renderer.draw(picture)
            if ((input.anyKey || input.quit) && !player.isOver) {
                isSkipped = true
                player.leave()
            }
        }

        override fun next() = if (player.isDark) (onKey?.takeIf { isSkipped } ?: then)() else null
    }

    /**
     * What runs until somebody plays: logo, credits, the parade, the high scores, the menu and all over again. In the
     * original a key leads to the next of these and only Escape to the menu; here everything does, as fingers have no Escape.
     */
    private fun title(music: SoundId? = SoundId.MUSIC_TITLE): Scene = Cut(CutsceneId.TITLE, music, ::menu) { credits(0) }

    private fun credits(page: Int): Scene = Text(data.texts.credits(page), null, CREDITS_FRAMES, DARK_FRAMES, ::menu) {
        if (page + 1 < Texts.CREDITS) credits(page + 1) else Cut(CutsceneId.CREDITS, onKey = ::menu) { showScores(::menu) }
    }

    private fun showScores(then: () -> Scene): Scene = Text(data.texts.highScores(highScores.entries), null, SCORES_FRAMES, DARK_FRAMES, then = then)

    private fun menu(): Scene = Menu(withMusic = false)

    private inner class Menu(private val withMusic: Boolean) : Scene {
        override var brightness = 0
        var isTyping = false
            private set
        private var age = 0
        private var blink = 0
        private var idle = 0
        private var leaving = false
        private var resumes = false

        /** Nobody plays: once more from the logo. */
        private var goesRound = false

        override fun step(input: Input) {
            if (age == 0 && withMusic) cues += SoundCue.Start(SoundId.MUSIC_TITLE)
            if (++age <= DARK_FRAMES) return
            if (!leaving) if (isTyping) type(input.typed) else choose(input)
            idle = if (isTyping || input.anyKey || input.tap != null || brightness < World.FULL_BRIGHTNESS) 0 else idle + 1
            if (!leaving && (idle > MENU_FRAMES || !isTyping && input.typed.any { it.lowercaseChar() == 'c' })) {
                goesRound = true
                leaving = true
            }
            brightness = minOf(brightness + if (leaving) -TEXT_FADE else TEXT_FADE, World.FULL_BRIGHTNESS)
            draw()
        }

        override fun next() = when {
            !leaving || brightness > 0 -> null
            goesRound -> title(music = null)
            resumes -> resume()
            else -> newGame()
        }

        private fun choose(input: Input) {
            val typed = input.typed.firstOrNull()
            when (input.function ?: input.tap?.let(::row) ?: if (typed == Input.ENTER) 1 else typed?.digitToIntOrNull()) {
                1 -> leaving = true
                2 -> {
                    isTyping = true
                    blink = 0
                    password = ""
                }
                3 -> settings = settings.copy(difficulty = Difficulty.entries.let { it[(settings.difficulty.ordinal + 1) % it.size] })
                4 -> settings = settings.copy(players = 3 - players)
                5 -> if (reached > 0) {
                    resumes = true
                    leaving = true
                }
            }
        }

        /** The original's lines are easy to miss with a finger, so the password's two count as well. */
        private fun row(at: Pair<Int, Int>): Int? = when (at.second) {
            in MENU_TOP until MENU_TOP + 5 * LINE -> (at.second - MENU_TOP) / LINE + 1
            in PASSWORD_ROW - LINE until PASSWORD_ROW + LINE -> 2
            else -> null
        }

        private fun type(keys: List<Char>) {
            blink++
            for (key in keys.map { it.uppercaseChar() }) when {
                key == Input.ENTER -> isTyping = false
                key == Input.BACKSPACE -> password = password.dropLast(1).also { blink = 0 }
                (key in 'A'..'Z' || key in '0'..'9') && password.length < PASSWORD_LENGTH -> {
                    password += key
                    blink = 0
                }
            }
        }

        private fun draw() {
            val menu = data.texts.menu(settings.difficulty.original, players - 1)
            val shown = when {
                !isTyping -> password.ifEmpty { NO_PASSWORD }
                password.length < PASSWORD_LENGTH && blink and 0x10 == 0 -> "$password?"
                else -> password
            }
            val lines = menu.lines.mapNotNull {
                when (it.y) {
                    MENU_TOP + 2 * LINE -> if (settings.difficulty == Difficulty.SUPER_EASY) it.copy(text = SUPER_EASY) else it
                    // The original's control options. TODO: they need a place when there is anything but a keyboard to choose.
                    MENU_TOP + 4 * LINE -> if (reached > 0) it.copy(text = RESUME + (reached + 1)) else null
                    PASSWORD_ROW -> null
                    else -> it
                }
            } + TextLine(shown, 0, PASSWORD_ROW)
            picture.clear()
            picture.drawTextScreen(data, menu.copy(lines = lines))
        }
    }

    private fun gameOver(score: Int): Scene = Dark { if (highScores.rank(score) == null) title() else NameEntry(score) }

    private inner class NameEntry(private val score: Int) : Scene {
        override var brightness = 0
        var isTyping = true
            private set
        private var name = ""
        private var age = 0
        private var blink = 0

        override fun step(input: Input) {
            if (age == 0) cues += SoundCue.Start(SoundId.MUSIC_ENDING)
            if (++age <= DARK_FRAMES) return
            if (isTyping) type(input.typed)
            brightness = minOf(brightness + if (isTyping) TEXT_FADE else -TEXT_FADE, World.FULL_BRIGHTNESS)
            draw()
        }

        override fun next() = if (!isTyping && brightness <= 0) showScores { Dark(::title) } else null

        private fun type(keys: List<Char>) {
            blink++
            for (key in keys.map { it.uppercaseChar() }) when {
                !isTyping -> return
                key == Input.ENTER -> {
                    isTyping = false
                    highScores = highScores.with(name, score)
                }
                key == Input.BACKSPACE -> name = name.dropLast(1).also { blink = 0 }
                HighScores.isAllowed(key) && name.length < HighScores.NAME_LENGTH -> {
                    name += key
                    blink = 0
                }
            }
        }

        private fun draw() {
            val cursor = if (isTyping && name.length < HighScores.NAME_LENGTH && blink and 0x10 == 0) "?" else ""
            val screen = data.texts.nameEntry()
            picture.clear()
            picture.drawTextScreen(data, screen.copy(lines = screen.lines + TextLine(name + cursor, 0, NAME_ROW)))
        }
    }

    /** As in the original an unknown password means level 1, without a word. */
    private fun newGame(): Scene {
        level = levels.indexOfFirst { it.password == password }.coerceAtLeast(0)
        settings = settings.reaching(level)
        lastWaterRow = STORY_WATER_ROW
        return Cut(CutsceneId.STORY) { Dark(::getReady) }
    }

    /** Like typing the password, but without the story. */
    private fun resume(): Scene {
        level = reached
        lastWaterRow = STORY_WATER_ROW
        return Dark(::getReady)
    }

    /** Waits [dark] frames, fades in, stays for [frames] or until a key, which leads to [onKey], and fades out. */
    private inner class Text(
        text: TextScreen,
        private val jingle: SoundId?,
        private val frames: Int,
        private val dark: Int = 0,
        private val onKey: (() -> Scene)? = null,
        private val then: () -> Scene,
    ) : Scene {
        override var brightness = 0
        private var age = 0
        private var held = 0
        private var isSkipped = false
        private var leaving = false

        init {
            picture.clear()
            picture.drawTextScreen(data, text)
        }

        override fun step(input: Input) {
            if (age == 0) jingle?.let { cues += SoundCue.Start(it) }
            if (input.anyKey && !leaving) {
                isSkipped = true
                leaving = true
            }
            if (++age <= dark) return
            if (brightness == World.FULL_BRIGHTNESS && ++held > frames) leaving = true
            brightness = minOf(brightness + if (leaving) -TEXT_FADE else TEXT_FADE, World.FULL_BRIGHTNESS)
        }

        override fun next() = if (leaving && brightness <= 0) (onKey?.takeIf { isSkipped } ?: then)() else null
    }

    /** The original waits in the dark until the music has faded. */
    private inner class Dark(private val then: () -> Scene) : Scene {
        override val brightness = 0
        private var age = 0

        override fun step(input: Input) {
            if (age++ == 0) cues += SoundCue.FadeOut
        }

        override fun next() = if (age >= FADE_FRAMES) then() else null
    }

    private inner class Play(val world: World) : Scene {
        override val brightness get() = world.brightness
        private val hud = Hud(data, players)
        private var hasMusic = false

        override fun step(input: Input) {
            if (!hasMusic) {
                cues += SoundCue.Start(SoundId.MUSIC_GAME) // the jingle may still be playing
                hasMusic = true
            }
            if (input.quit) world.quit()
            hud.update(world)
            world.step(*input.keys.toTypedArray())
            cues += world.sounds
            renderer.draw(world, picture)
            hud.draw(picture)
            lastWaterRow = world.waterRow
        }

        override fun next(): Scene? = if (world.isOver) Dark(::leave) else null

        private fun leave(): Scene = when {
            world.isCleared && level == levels.lastIndex -> Cut(CutsceneId.ENDING, SoundId.MUSIC_ENDING) { gameOver(world.score) }
            world.isCleared -> {
                level++
                settings = settings.reaching(level)
                getReady(world.score, world.lives, world.multiplier)
            }
            world.lives > 1 -> getReady(world.score, world.lives - 1)
            else -> Text(data.texts.gameOver(), SoundId.JINGLE_GAME_OVER, GAME_OVER_FRAMES) { gameOver(world.score) }
        }
    }

    private fun getReady(score: Int = 0, lives: Int = LIVES, multiplier: Int = 1): Scene =
        Text(data.texts.getReady(level + 1, levels[level]), SoundId.JINGLE_GET_READY, Int.MAX_VALUE) {
            Play(World(data, levels[level], players, settings.difficulty, score, lives, multiplier, classic, clockSeconds(), lastWaterRow))
        }

    companion object {
        const val STEPS_PER_SECOND = 70
        private const val TEXT_FADE = 4
        private const val GAME_OVER_FRAMES = 700
        private const val CREDITS_FRAMES = 350
        private const val SCORES_FRAMES = 1400
        private const val MENU_FRAMES = 2100
        private const val FADE_FRAMES = 126 // 1.8 s
        private const val LIVES = 3

        /** The original shows the story before each game; its water matters to the first rain. */
        private const val STORY_WATER_ROW = 180

        private const val DARK_FRAMES = 40
        private const val MENU_TOP = 72
        private const val LINE = 16
        private const val PASSWORD_ROW = 176
        private const val PASSWORD_LENGTH = 20
        private const val NAME_ROW = 160
        private const val NO_PASSWORD = "NONE"
        private const val SUPER_EASY = " F3: SUPER EASY"
        private const val RESUME = " F5: RESUME LEVEL "
        private const val HIGH_SCORES = "highscores"
        private const val SETTINGS = "settings"
    }
}
