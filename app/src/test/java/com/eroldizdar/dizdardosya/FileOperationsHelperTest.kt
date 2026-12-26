package com.eroldizdar.dizdardosya

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileOperationsHelperTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun zipAndUnzip_roundTripSingleAndNestedDirectory() {
        val srcRoot = tempFolder.newFolder("src")
        val subDir = File(srcRoot, "sub").apply { mkdirs() }
        val singleFile = File(srcRoot, "hello.txt").apply { writeText("Merhaba Dizdar") }
        File(subDir, "nested.log").writeText("line1\nline2")
        val destDir = tempFolder.newFolder("out")

        val zipResult = FileOperationsHelper.zipFiles(listOf(singleFile, subDir), destDir, "bundle")
        assertTrue(zipResult.isSuccess)
        val zipFile = zipResult.getOrThrow()
        assertTrue(zipFile.exists())
        assertEquals("bundle.zip", zipFile.name)

        val extractParent = tempFolder.newFolder("extracted")
        val unzipResult = FileOperationsHelper.unzipFile(zipFile, extractParent)
        assertTrue(unzipResult.isSuccess)
        val extractedDir = unzipResult.getOrThrow()
        assertEquals("Merhaba Dizdar", File(extractedDir, "hello.txt").readText())
        assertEquals("line1\nline2", File(extractedDir, "sub/nested.log").readText())
    }

    @Test
    fun searchFiles_respectsIncludeHiddenFlag() {
        val root = tempFolder.newFolder("search")
        File(root, "report.txt").writeText("a")
        File(root, ".hidden_report.txt").writeText("b")
        val sub = File(root, "docs").apply { mkdirs() }
        File(sub, "REPORT_final.pdf").writeText("c")

        val visibleOnly = FileOperationsHelper.searchFiles(root, "report", includeHidden = false)
        assertEquals(listOf("REPORT_final.pdf", "report.txt").sorted(), visibleOnly.map { it.name }.sorted())

        val withHidden = FileOperationsHelper.searchFiles(root, "report", includeHidden = true)
        assertEquals(
            listOf(".hidden_report.txt", "REPORT_final.pdf", "report.txt").sorted(),
            withHidden.map { it.name }.sorted()
        )
    }

    @Test
    fun computeProperties_countsFilesFoldersAndTotalBytes() {
        val root = tempFolder.newFolder("props")
        val sub = File(root, "nested").apply { mkdirs() }
        File(root, "a.bin").writeBytes(ByteArray(100))
        File(sub, "b.bin").writeBytes(ByteArray(250))

        val props = FileOperationsHelper.computeProperties(root)
        assertTrue(props.isDirectory)
        assertEquals(2, props.fileCount)
        assertEquals(1, props.folderCount)
        assertEquals(350L, props.sizeBytes)
    }

    @Test
    fun readTextPreview_handlesNormalAndTruncatedFiles() {
        val dir = tempFolder.newFolder("preview")
        val small = File(dir, "small.txt").apply { writeText("Hello World") }
        val smallRes = FileOperationsHelper.readTextPreview(small, maxBytes = 64)
        assertTrue(smallRes.isSuccess)
        assertEquals("Hello World", smallRes.getOrThrow().first)
        assertFalse(smallRes.getOrThrow().second)

        val large = File(dir, "large.txt").apply { writeText("0123456789ABCDEF") }
        val largeRes = FileOperationsHelper.readTextPreview(large, maxBytes = 10)
        assertTrue(largeRes.isSuccess)
        assertEquals("0123456789", largeRes.getOrThrow().first)
        assertTrue(largeRes.getOrThrow().second)
    }
}
