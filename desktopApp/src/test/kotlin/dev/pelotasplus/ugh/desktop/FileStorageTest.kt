package dev.pelotasplus.ugh.desktop

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileStorageTest {
    @Test
    fun keepsTheTextAndIsQuietAboutFailures() {
        val dir = Files.createTempDirectory("ugh").toFile()
        try {
            val storage = FileStorage(dir.resolve("new"))
            assertNull(storage.load("scores"))
            storage.save("scores", "1 A")
            storage.save("settings", "2 B")
            assertEquals("1 A", FileStorage(dir.resolve("new")).load("scores"))
            FileStorage(dir.resolve("new/scores.txt")).save("scores", "3 C") // not a directory
            assertEquals("1 A", storage.load("scores"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
