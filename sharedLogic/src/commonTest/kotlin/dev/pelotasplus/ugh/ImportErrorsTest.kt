package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.data.ImportException
import dev.pelotasplus.ugh.data.UghImporter
import dev.pelotasplus.ugh.data.sha1
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Needs no game files; runs on every target. */
class ImportErrorsTest {
    @Test
    fun sha1KnownValues() {
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", sha1(ByteArray(0)))
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", sha1("abc".encodeToByteArray()))
        assertEquals("34aa973cd4c4daa4f61eeb2bdbad27316534016f", sha1(ByteArray(1_000_000) { 'a'.code.toByte() }))
    }

    @Test
    fun rejectsOtherFiles() {
        for (file in listOf(ByteArray(0), ByteArray(5000), dosFile(5000), dosFile(500_000))) {
            assertFailsWith<ImportException> { UghImporter.import(file) }
        }
    }

    @Test
    fun damagedPackedFilesFailCleanly() {
        for (seed in 0 until 200) {
            val file = Random(seed).nextBytes(139_685)
            "MZ".encodeToByteArray().copyInto(file)
            "PKLITE".encodeToByteArray().copyInto(file, 0x1E)
            assertFailsWith<ImportException> { UghImporter.import(file) }
        }
    }

    private fun dosFile(size: Int) = ByteArray(size).also { "MZ".encodeToByteArray().copyInto(it) }
}
