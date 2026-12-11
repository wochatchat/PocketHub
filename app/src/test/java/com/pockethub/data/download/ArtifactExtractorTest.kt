package com.pockethub.data.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArtifactExtractorTest {
    @Test
    fun `restore reuses completed extraction only for its source zip`() = runBlocking {
        val root = Files.createTempDirectory("artifact-extractor").toFile()
        try {
            val zipFile = zip(root, "artifact.zip", mapOf("app/build.apk" to "version one"))
            val destination = File(root, "extracted")
            val extractor = ArtifactExtractor()

            val first = extractor.restoreOrExtract(zipFile, destination)
            assertEquals("app/build.apk", first.single().name)
            assertEquals("version one", File(first.single().path).readText())

            File(first.single().path).writeText("cached")
            assertEquals("cached", File(extractor.restoreOrExtract(zipFile, destination).single().path).readText())

            val replacementZip = zip(root, "replacement.zip", mapOf("app/build.apk" to "a replacement with different bytes"))
            assertEquals("a replacement with different bytes", File(extractor.restoreOrExtract(replacementZip, destination).single().path).readText())

            val refreshed = extractor.restoreOrExtract(zipFile, destination)
            assertEquals("version one", File(refreshed.single().path).readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `empty zip is a completed reusable extraction`() = runBlocking {
        val root = Files.createTempDirectory("empty-artifact").toFile()
        try {
            val zipFile = zip(root, "empty.zip", emptyMap())
            val destination = File(root, "empty")
            val extractor = ArtifactExtractor()

            assertTrue(extractor.restoreOrExtract(zipFile, destination).isEmpty())
            assertTrue(extractor.restoreOrExtract(zipFile, destination).isEmpty())
            assertTrue(File(root, ".empty.pockethub-complete").isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `restore discards stale files without a matching completion marker`() = runBlocking {
        val root = Files.createTempDirectory("partial-artifact").toFile()
        try {
            val zipFile = zip(root, "artifact.zip", mapOf("real.txt" to "valid"))
            val destination = File(root, "extracted")
            destination.mkdirs()
            File(destination, "partial.txt").writeText("interrupted")

            val files = ArtifactExtractor().restoreOrExtract(zipFile, destination)
            assertEquals(listOf("real.txt"), files.map { it.name })
            assertFalse(File(destination, "partial.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `cancellation leaves no reusable completion marker`() = runBlocking {
        val root = Files.createTempDirectory("cancel-artifact").toFile()
        try {
            val zipFile = zip(root, "large.zip", mapOf("large.bin" to "0123456789abcdef".repeat(100_000)))
            val destination = File(root, "extracted")
            val extractor = ArtifactExtractor()
            var checks = 0

            try {
                extractor.extract(zipFile, destination) {
                    if (++checks == 4) throw CancellationException("left screen")
                }
                fail("Expected cancellation")
            } catch (_: CancellationException) {
                assertFalse(File(root, ".extracted.pockethub-complete").exists())
            }

            assertEquals("large.bin", extractor.restoreOrExtract(zipFile, destination).single().name)
        } finally {
            root.deleteRecursively()
        }
    }

    private fun zip(root: File, name: String, entries: Map<String, String>): File {
        val file = File(root, name)
        ZipOutputStream(file.outputStream()).use { output ->
            entries.forEach { (entry, value) ->
                output.putNextEntry(ZipEntry(entry))
                output.write(value.toByteArray())
                output.closeEntry()
            }
        }
        return file
    }
}
