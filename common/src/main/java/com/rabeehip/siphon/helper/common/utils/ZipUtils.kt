package com.rabeehip.siphon.helper.common.utils

import android.system.Os
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import org.apache.commons.io.IOUtils
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files

object ZipUtils {
    fun unzip(sourceFile: File?, targetDirectory: File) {
        val file = requireNotNull(sourceFile) { "sourceFile must not be null" }
        if (!targetDirectory.exists()) targetDirectory.mkdirs()
        val targetCanonicalPath = targetDirectory.canonicalPath
        val targetPrefix = targetCanonicalPath + File.separator

        ZipFile.Builder().setFile(file).get().use { zipFile ->
            val entries = zipFile.entries
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val entryDestination = File(targetDirectory, entry.name)
                val entryCanonicalPath = entryDestination.canonicalPath
                // prevent zipSlip
                if (!entryCanonicalPath.startsWith(targetPrefix) && entryCanonicalPath != targetCanonicalPath) {
                    throw IllegalAccessException("Entry is outside of the target dir: " + entry.name)
                }
                if (entry.isDirectory) {
                    entryDestination.mkdirs()
                } else if (entry.isUnixSymlink) {
                    entryDestination.parentFile?.mkdirs()
                    zipFile.getInputStream(entry).use { `in` ->
                        val symlink = IOUtils.toString(`in`, StandardCharsets.UTF_8)
                        val symlinkFile = File(symlink)
                        val resolvedTargetPath = if (symlinkFile.isAbsolute) {
                            symlinkFile.canonicalPath
                        } else {
                            File(entryDestination.parentFile, symlink).canonicalPath
                        }
                        if (!resolvedTargetPath.startsWith(targetPrefix) && resolvedTargetPath != targetCanonicalPath) {
                            throw IllegalAccessException("Symlink target is outside of the target dir: ${entry.name} -> $symlink")
                        }
                        Files.deleteIfExists(entryDestination.toPath())
                        Os.symlink(symlink, entryDestination.absolutePath)
                    }
                } else {
                    entryDestination.parentFile?.mkdirs()
                    zipFile.getInputStream(entry).use { `in` ->
                        FileOutputStream(entryDestination).use { out ->
                            IOUtils.copy(`in`, out)
                        }
                    }
                }
            }
        }
    }

    fun unzip(inputStream: InputStream?, targetDirectory: File) {
        val stream = requireNotNull(inputStream) { "inputStream must not be null" }
        if (!targetDirectory.exists()) targetDirectory.mkdirs()
        val targetCanonicalPath = targetDirectory.canonicalPath
        val targetPrefix = targetCanonicalPath + File.separator

        ZipArchiveInputStream(BufferedInputStream(stream)).use { zis ->
            var entry: ZipArchiveEntry?
            while (zis.nextEntry.also { entry = it } != null) {
                val current = entry!!
                val entryDestination = File(targetDirectory, current.name)
                val entryCanonicalPath = entryDestination.canonicalPath
                // prevent zipSlip
                if (!entryCanonicalPath.startsWith(targetPrefix) && entryCanonicalPath != targetCanonicalPath) {
                    throw IllegalAccessException("Entry is outside of the target dir: " + current.name)
                }
                if (current.isDirectory) {
                    entryDestination.mkdirs()
                } else {
                    entryDestination.parentFile?.mkdirs()
                    FileOutputStream(entryDestination).use { out -> IOUtils.copy(zis, out) }
                }
            }
        }
    }
}
