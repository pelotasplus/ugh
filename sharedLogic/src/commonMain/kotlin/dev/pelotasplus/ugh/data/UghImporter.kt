package dev.pelotasplus.ugh.data

import dev.pelotasplus.ugh.render.Palette
import dev.pelotasplus.ugh.render.Sprite

/**
 * Reads the player's own ugh.exe. All offsets are into the unpacked program
 * image; the formats are described in ugh.chani, section THE IMPORT.
 */
object UghImporter {
    private const val IMAGE_SHA1 = "a2c46cf24c71186192c828ab5a307bbf462717ee"
    private const val IMAGE_SIZE = 409_278
    private const val MZ_HEADER = 0xA00

    /** Made by unpack-exe.py for development; the unpacked file some copies come with; as shipped. All import the same. */
    val FILE_NAMES = listOf("ugh-unpacked.exe", "ugh1.exe", "ugh.exe")

    fun isDosProgram(file: ByteArray): Boolean = file.size >= MZ_HEADER && Bytes(file).ascii(0, 2) == "MZ"

    /** @throws ImportException when [file] is not the known release, packed or unpacked. */
    fun import(file: ByteArray): GameData {
        if (!isDosProgram(file)) {
            throw ImportException("This file is not a DOS program.")
        }
        val image = when {
            Pklite.isPacked(file) -> Pklite.unpack(file)
            file.size >= MZ_HEADER + IMAGE_SIZE -> file.copyOfRange(MZ_HEADER, MZ_HEADER + IMAGE_SIZE)
            else -> file
        }
        if (sha1(image) != IMAGE_SHA1) {
            throw ImportException("This file is not the known release of Ugh! (1992).")
        }
        return ImageReader(Bytes(image)).read()
    }
}

private class ImageReader(private val image: Bytes) {
    private val ds = image.at(0x5C090)
    private val code = image.at(0x13B0)

    fun read() = GameData(
        palette = Palette(image.copy(0x2BC60, 128 * 3)),
        sprites = List(SPRITES, ::sprite),
        pictures = listOf(picture(0x2D9A0, 280), picture(0x2BF60, 280), picture(0x2F9E0, 140), picture(0x2FB70, 420)),
        maps = PackIce.decode(image.at(0x1A380)).let { m ->
            List(100) { s -> IntArray(320) { m[320 * s + it].toInt() and 0xFF } }
        },
        waterLine = List(3, ::waterLine),
        onePlayerLevels = List(69) { level(it, 0) },
        teamLevels = List(81) { level(it, 1) },
        animations = animations(),
        cavemen = CavemanType.entries.associateWith(::caveman),
        items = List(ITEMS, ::item),
        constants = Constants(
            crashImpact = List(3) { ds.u16(0x262E + 2 * it) },
            multiplierCap = List(3) { ds.u16(0x2628 + 2 * it) },
            rngSeed = List(4) { code.u16(0x4EF7 + 2 * it) },
            flyerPoints = ds.u16(FLYER + 0x3A),
            chargerPoints = ds.u16(CHARGER + 0x3A),
            blowerPoints = ds.u16(BLOWER + 0x3A),
        ),
        texts = Texts(ds),
        highScores = List(5) {
            val p = 0xC86 + 21 * it
            HighScore(ds.ascii(p, 12).trimEnd(), ds.ascii(p + 14, 6).trim().toInt())
        },
        cutscenes = mapOf(
            CutsceneId.TITLE to cutscene(0x24DE, 0),
            CutsceneId.STORY to cutscene(0x1792, 0),
            CutsceneId.CREDITS to cutscene(0x1E40, 90),
            CutsceneId.ENDING to cutscene(0x1020, 0),
        ),
        sounds = SoundId.entries.associateWith { parseSound(image.at(it.segment * 16)) },
    )

    // ---- pictures

    private fun sprite(id: Int): Sprite {
        val entry = image.at(0x5B630 + 4 * id)
        val width = entry.u8(2)
        val height = entry.u8(3)
        val bank = when {
            id >= 0x223 -> 0x4E830
            id >= 0x12A -> 0x438A0
            id >= 0xD9 -> 0x37A70
            else -> 0x1E1F0
        }
        val columns = image.copy(bank + entry.u16(0), width * height) // stored column by column
        return Sprite(width, height, ByteArray(width * height) { columns[it % width * height + it / width] })
    }

    private fun picture(at: Int, hold: Int): Picture {
        val b = PackIce.decode(image.at(at))
        return Picture(b.copyOf(64_000), Palette(b.copyOfRange(64_000, 64_768)), hold)
    }

    /** The surface is not a table but unrolled `mov [di+n],reg` code, one plane of 80 bytes after another. */
    private fun waterLine(frame: Int): ByteArray {
        val out = ByteArray(320)
        var p = code.u16(0x2DB3 + 2 * frame)
        var plane = 0
        while (code.u8(p) != 0xB0) {
            if (code.u8(p) == 0xD0) { // shl al,1 / out dx,al: next plane
                plane++
                p += 3
                continue
            }
            val modRm = code.u8(p + 1)
            val hasOffset = modRm shr 6 != 0
            val color = when (modRm shr 3 and 7) {
                4 -> 0x54
                3 -> 0x55
                7 -> 0x56
                1 -> 0x57
                else -> 0x58
            }
            out[4 * (if (hasOffset) code.u8(p + 2) else 0) + plane] = color.toByte()
            p += if (hasOffset) 3 else 2
        }
        return out
    }

    // ---- levels

    /** Heights are stored for the Amiga's 256 lines. */
    private fun y34(v: Int) = v - (v shr 2)

    /** Times are stored for the Amiga's slower clock. */
    private fun frames(v: Int) = v + (v shr 1)

    private fun level(n: Int, mode: Int): Level {
        val d = ds.at(ds.u16(ds.u16(0x2909 + 2 * mode) + 2 * n))
        return Level(
            password = ds.cstr(ds.skipStrings(ds.u16(0xEA + 2 * mode), n)).let(Texts::decode),
            title = Texts.layout(ds.cstr(d.u16(0xA)), 0),
            screen = d.u16(0) / 320,
            cavemenNeeded = d.u8(8),
            wind = d.u8(0xC),
            waterLevel = minOf(y34(d.s16(0x15)) and 0xFFFF, 0x17E0),
            waterSpeed = d.s16(0x17),
            crafts = listOf(0xD, 0x11).map { Position(d.s16(it) - 0x200, y34(d.s16(it + 2)) - 0x140) },
            platforms = records(d.u16(2)) { p ->
                Platform(ds.s16(p), ds.s16(p + 2), y34(ds.s16(p + 4)), ds.s16(p + 6), ds.s16(p + 8), ds.s16(p + 10), ds.s16(p + 12)) to 16
            },
            actors = records(d.u16(4)) { actor(it) to 6 },
            enemies = records(d.u16(6), ::enemy),
        )
    }

    /** [read] returns the record and its size; the list ends with 0xFFFF. */
    private fun <T> records(at: Int, read: (Int) -> Pair<T, Int>): List<T> {
        val out = mutableListOf<T>()
        var p = at
        while (ds.u16(p) != 0xFFFF) {
            val (record, size) = read(p)
            out += record
            p += size
        }
        return out
    }

    private fun actor(p: Int): LevelActor {
        val type = ds.u16(p)
        if (type == STONE) return LevelActor.Stone(ds.u16(p + 2))
        val trip = records(ds.u16(p + 4)) { (ds.u16(it) to frames(ds.s16(it + 2))) to 4 }
        return LevelActor.Caveman(CavemanType.at(type), trip.map { it.first }, trip.dropLast(1).map { it.second })
    }

    private fun enemy(p: Int): Pair<LevelEnemy, Int> = when (val type = ds.u16(p)) {
        TREE -> LevelEnemy.Tree(ds.u16(p + 2), ds.words(ds.u16(p + 4)).map { (it - ITEM_TABLE) / ITEM_SIZE }) to 6
        FLYER -> LevelEnemy.Flyer(frames(ds.s16(p + 4)), ds.s16(p + 6)) to 8
        CHARGER -> LevelEnemy.Charger(ds.u16(p + 2), ds.s16(p + 6).let { (it shr 2) - it }) to 8
        BLOWER -> LevelEnemy.Blower(ds.s16(p + 2) * 32, y34(ds.s16(p + 4) * 32) - 0x2C0) to 10
        else -> error("unknown enemy $type")
    }

    // ---- tables

    private fun animations(): Animations {
        fun charger(at: Int) = Sided(ds.words(ds.u16(CHARGER + at)), ds.words(ds.u16(CHARGER + at + 2)))
        return Animations(
            crafts = listOf((0xDA..0xDF).toList(), (0xE0..0xE5).toList()),
            flyer = Sided(ds.words(0xD00), ds.words(0xD1A)),
            flyerShot = Sided(ds.words(0xD34), ds.words(0xD38)),
            blower = ds.words(0xDE4),
            blowerOut = ds.words(0xDFA),
            tree = ds.words(0xDFE),
            treeHit = ds.words(0xE1C),
            charger = ChargerAnimations(charger(0x22), charger(0x26), charger(0x2A), charger(0x2E), charger(0x36)),
            cavemen = CavemanType.entries.associateWith { type ->
                fun list(o: Int) = ds.words(ds.u16(type.address + o))
                CavemanAnimations(list(0x2E), list(0x30), Sided(list(0x32), list(0x34)), list(0x36), list(0x38))
            },
        )
    }

    private fun caveman(type: CavemanType): CavemanStats {
        val p = ds.at(type.address)
        return CavemanStats(
            p.s16(0), p.s16(2), p.s16(4), p.s16(6), p.s16(0x40), p.s16(0x42), p.s16(0x44), p.s16(0x46),
            CavemanType.at(p.u16(0x48)),
        )
    }

    private fun item(i: Int): Item {
        val p = ds.at(ITEM_TABLE + ITEM_SIZE * i)
        return Item(p.u16(0), p.u16(2), p.u16(12), p.u16(14), p.u16(16), ItemKind.entries[p.u16(18)])
    }

    private fun cutscene(at: Int, screen: Int) = Cutscene(
        screen = screen,
        waterRow = if (screen == 0) 180 else 192,
        hasTitle = screen != 0,
        actors = ds.words(at).map { p ->
            CutsceneActor(
                x = ds.s16(p),
                y = ds.s16(p + 2),
                framesPerStep = ds.u16(p + 4),
                special = when (ds.u16(p + 6)) {
                    0x989 -> CutsceneSpecial.ENDS_SCENE_WHEN_HIDDEN
                    0x99F -> CutsceneSpecial.CROPPED_AT_RIGHT_EDGE
                    else -> null
                },
                script = script(p + 8),
            )
        },
    )

    /** 0x8000 closes a repeat; outside one it ends the script. */
    private fun script(at: Int): List<CutsceneStep> {
        val out = mutableListOf<CutsceneStep>()
        var p = at
        var inside = false
        while (true) {
            val v = ds.u16(p)
            p += 2
            when {
                v < 0x8000 -> {
                    out += CutsceneStep.Show(v, ds.s8(p), ds.s8(p + 1))
                    p += 2
                }
                v != 0x8000 -> {
                    out += CutsceneStep.Repeat(0x10000 - v)
                    inside = true
                }
                inside -> {
                    out += CutsceneStep.EndRepeat
                    inside = false
                }
                else -> return out
            }
        }
    }

    private companion object {
        const val SPRITES = 662
        const val STONE = 0x78DC
        const val TREE = 0x76E4
        const val FLYER = 0x7630
        const val CHARGER = 0x766C
        const val BLOWER = 0x76A8
        const val ITEM_TABLE = 0x7970
        const val ITEM_SIZE = 20
        const val ITEMS = 11
    }
}
