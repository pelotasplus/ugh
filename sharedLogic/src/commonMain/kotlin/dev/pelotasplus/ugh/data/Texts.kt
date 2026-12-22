package dev.pelotasplus.ugh.data

/** Left end in pixels. Characters are 16 px wide. */
data class TextLine(val text: String, val x: Int, val y: Int)

/** [hasTitle]: the "Ugh!" heading is drawn on top. */
data class TextScreen(val waterRow: Int, val hasTitle: Boolean, val lines: List<TextLine>)

private const val DRY = 200
private const val FONT = 0x237

// The font has these three behind the ASCII ones, in place of [ \ ].
private val UMLAUTS = mapOf('Ä' to 0x5B, 'Ö' to 0x5C, 'Ü' to 0x5D)
private val CP437 = mapOf(0x8E to 'Ä', 0x99 to 'Ö', 0x9A to 'Ü')

/** Sprite number of a character. */
fun fontSprite(c: Char): Int = FONT + (UMLAUTS[c] ?: c.code)

/** The game's text screens, built from its own strings. */
class Texts internal constructor(private val ds: Bytes) {
    val difficulties = List(3) { label(0xDA, it) }
    val modes = List(2) { label(0xE0, it) }

    /** Keyboard, joystick A, joystick B. */
    val devices = List(3) { label(0xE4, it) }

    private val creditsAt = List(CREDITS) { ds.skipStrings(0x91F, it) }

    fun menu(difficulty: Int, mode: Int) = TextScreen(
        175, true,
        layout(ds.cstr(0xAE4).put(0xB0D - 0xAE4, difficulties[difficulty]).put(0xB19 - 0xAE4, modes[mode]), 72),
    )

    fun options(device1: Int, device2: Int) = TextScreen(
        DRY, false,
        layout(ds.cstr(0xB64).put(0xB73 - 0xB64, devices[device1]).put(0xB8D - 0xB64, devices[device2]), 80),
    )

    /** [page] 0..7. */
    fun credits(page: Int): TextScreen {
        val s = ds.cstr(creditsAt[page])
        val rows = s.count { it == NEW_LINE || it == HALF_LINE } + 1
        return TextScreen(DRY, true, layout(s, (0x90 - 16 * rows) / 2 + 0x38))
    }

    /** The table as shipped. */
    internal fun defaultScores() = TextScreen(DRY, true, layout(ds.cstr(0xC7B), 80))

    fun highScores(scores: List<HighScore>): TextScreen {
        val shipped = defaultScores()
        val rows = shipped.lines.takeLast(scores.size).zip(scores) { line, s ->
            line.copy(text = s.name.padEnd(12) + "  " + s.score.toString().padStart(6))
        }
        return shipped.copy(lines = shipped.lines.dropLast(scores.size) + rows)
    }

    /** Without the typed name, which goes to y = 160. */
    fun nameEntry() = TextScreen(159, true, layout(ds.cstr(0xC23).copyOf(0xC6D - 0xC23), 80))

    fun getReady(number: Int, level: Level): TextScreen {
        val heading = ds.cstr(0xBF6).put(7, number.toString().padStart(2, '0'))
        val lines = layout(heading, 32) +
            level.title.map { it.copy(y = it.y + 64) } +
            layout(ds.cstr(0xC00), 160) + TextLine(level.password, 0, 176)
        return TextScreen(175, false, lines)
    }

    fun gameOver() = TextScreen(DRY, false, layout(ds.cstr(0xC0C), 72))

    private fun label(table: Int, i: Int) = decode(ds.cstr(ds.u16(table + 2 * i)))

    private fun IntArray.put(at: Int, text: String) = copyOf().also { s -> text.forEachIndexed { i, c -> s[at + i] = c.code } }

    companion object {
        const val CREDITS = 8
        private const val NEW_LINE = 0x0D
        private const val HALF_LINE = 0xFD
        private const val CENTRED = 0xFE

        internal fun decode(s: IntArray) = s.map { CP437[it] ?: it.toChar() }.joinToString("")

        /** Control codes to placed lines; blank lines are dropped. */
        internal fun layout(s: IntArray, top: Int): List<TextLine> {
            val out = mutableListOf<TextLine>()
            var y = top
            var from = 0
            while (from <= s.size) {
                var to = from
                while (to < s.size && s[to] != NEW_LINE && s[to] != HALF_LINE) to++
                val centred = from < to && s[from] == CENTRED
                val text = decode(s.copyOfRange(if (centred) from + 1 else from, to))
                if (text.isNotBlank()) out += TextLine(text, if (centred) (320 - 16 * text.length) / 2 else 0, y)
                y += if (to < s.size && s[to] == HALF_LINE) 8 else 16
                from = to + 1
            }
            return out
        }
    }
}
