package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.audio.Opl2
import java.io.File
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals

class ChipTest {
    /** All the game's sounds, and random patches and notes. */
    @Test
    fun equalsNukedOpl3SampleForSample() {
        val files = Original.reference("sound/chip").listFiles { f -> f.extension == "regs" }!!.sorted()
        assertEquals(14, files.size)
        files.parallelStream().forEach { assertEquals(File(it.path.replace(".regs", ".crc")).readLines(), play(it), it.name) }
    }

    /** One CRC per second. */
    private fun play(file: File): List<String> {
        val chip = Opl2()
        val result = mutableListOf<String>()
        val crc = CRC32()
        var at = 0
        fun close() {
            result += "%08x".format(crc.value)
            crc.reset()
        }
        file.forEachLine { line ->
            val words = line.split(' ')
            while (at < words[0].toInt()) {
                val sample = chip.next()
                crc.update(sample)
                crc.update(sample shr 8)
                if (++at % Opl2.RATE == 0) close()
            }
            if (words.size == 3) chip.write(words[1].toInt(16), words[2].toInt(16))
        }
        if (at % Opl2.RATE != 0) close()
        return result
    }
}
