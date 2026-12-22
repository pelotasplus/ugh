package dev.pelotasplus.ugh.desktop

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class DataDirTest {
    @Test
    fun parsesBothFormsAndDefault() {
        assertEquals("./game-data", dataDirArg(arrayOf()))
        assertEquals("/x", dataDirArg(arrayOf("--data-dir", "/x")))
        assertEquals("/y", dataDirArg(arrayOf("--data-dir=/y")))
    }

    @Test
    fun rejectsMissingOrBlankPath() {
        for (args in listOf(arrayOf("--data-dir"), arrayOf("--data-dir", " "), arrayOf("--data-dir=")))
            assertFailsWith<IllegalArgumentException>(args.joinToString()) { dataDirArg(args) }
    }

    @Test
    fun level() {
        assertNull(levelArg(arrayOf("--data-dir", "/x")))
        assertEquals(42, levelArg(arrayOf("--level", "42")))
        assertEquals(69, levelArg(arrayOf("--level=69")))
        for (args in listOf(arrayOf("--level"), arrayOf("--level", "0"), arrayOf("--level=70"), arrayOf("--level", "x")))
            assertFailsWith<IllegalArgumentException>(args.joinToString()) { levelArg(args) }
    }

    @Test
    fun findsEitherExeInAnyCase() {
        val dir = createTempDirectory().toFile()
        try {
            assertNull(findExe(File(dir, "missing")))
            assertNull(findExe(dir))
            File(dir, "UGH.EXE").writeText("packed")
            assertEquals("packed", findExe(dir)?.readText())
            File(dir, "ugh1.exe").writeText("unpacked")
            assertEquals("unpacked", findExe(dir)?.readText())
        } finally {
            dir.deleteRecursively()
        }
    }
}
