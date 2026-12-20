package com.rabeehip.siphon.helper.common

import com.rabeehip.siphon.helper.common.utils.ZipUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipUtilsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createZipBytes(entries: Map<String, String?>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                if (content != null) {
                    zos.write(content.toByteArray(StandardCharsets.UTF_8))
                }
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Test
    fun unzipFileExtractsNestedEntries() {
        val zipFile = tempFolder.newFile("sample.zip")
        val bytes = createZipBytes(
            mapOf(
                "usr/lib/" to null,
                "usr/lib/hello.txt" to "siphon-helper",
                "usr/etc/tls/cert.pem" to "CERT_DATA"
            )
        )
        FileOutputStream(zipFile).use { it.write(bytes) }

        val targetDir = File(tempFolder.root, "out_file")
        ZipUtils.unzip(zipFile, targetDir)

        val hello = File(targetDir, "usr/lib/hello.txt")
        val cert = File(targetDir, "usr/etc/tls/cert.pem")
        assertTrue(hello.exists())
        assertEquals("siphon-helper", hello.readText(StandardCharsets.UTF_8))
        assertTrue(cert.exists())
        assertEquals("CERT_DATA", cert.readText(StandardCharsets.UTF_8))
    }

    @Test
    fun unzipStreamExtractsNestedEntries() {
        val bytes = createZipBytes(
            mapOf(
                "nested/dir/data.txt" to "stream-content"
            )
        )
        val targetDir = File(tempFolder.root, "out_stream")
        ZipUtils.unzip(ByteArrayInputStream(bytes), targetDir)

        val extracted = File(targetDir, "nested/dir/data.txt")
        assertTrue(extracted.exists())
        assertEquals("stream-content", extracted.readText(StandardCharsets.UTF_8))
    }

    @Test
    fun unzipFileRejectsZipSlip() {
        val zipFile = tempFolder.newFile("evil.zip")
        val bytes = createZipBytes(mapOf("../../escaped.txt" to "bad"))
        FileOutputStream(zipFile).use { it.write(bytes) }

        val targetDir = File(tempFolder.root, "safe_dir")
        try {
            ZipUtils.unzip(zipFile, targetDir)
            fail("Expected IllegalAccessException for ZipSlip path")
        } catch (expected: IllegalAccessException) {
            assertTrue(expected.message!!.contains("outside of the target dir"))
        }
        assertFalse(File(tempFolder.root, "escaped.txt").exists())
    }

    @Test
    fun unzipStreamRejectsZipSlip() {
        val bytes = createZipBytes(mapOf("../escaped_stream.txt" to "bad"))
        val targetDir = File(tempFolder.root, "safe_stream_dir")
        try {
            ZipUtils.unzip(ByteArrayInputStream(bytes), targetDir)
            fail("Expected IllegalAccessException for ZipSlip path")
        } catch (expected: IllegalAccessException) {
            assertTrue(expected.message!!.contains("outside of the target dir"))
        }
        assertFalse(File(tempFolder.root, "escaped_stream.txt").exists())
    }
}
