package com.rabeehip.siphon.helper.ffmpeg

import android.content.Context
import com.rabeehip.siphon.helper.SiphonHelperException
import com.rabeehip.siphon.helper.common.SharedPrefsHelper
import com.rabeehip.siphon.helper.common.SharedPrefsHelper.update
import com.rabeehip.siphon.helper.common.utils.ZipUtils.unzip
import org.apache.commons.io.FileUtils
import java.io.File

object SiphonFFmpeg {
    @Volatile
    private var initialized = false
    private var binDir: File? = null

    @Synchronized
    fun init(appContext: Context) {
        if (initialized) return
        val baseDir = File(appContext.noBackupFilesDir, baseName)
        if (!baseDir.exists()) baseDir.mkdirs()
        binDir = File(appContext.applicationInfo.nativeLibraryDir)
        val packagesDir = File(baseDir, packagesRoot)
        val ffmpegDir = File(packagesDir, ffmpegDirName)
        initFFmpeg(appContext, ffmpegDir)
        initialized = true
    }

    fun isInitialized(): Boolean = initialized

    private fun initFFmpeg(appContext: Context, ffmpegDir: File) {
        val ffmpegLib = File(binDir, ffmpegLibName)
        if (!ffmpegLib.exists()) {
            return
        }
        val ffmpegVersion = "${ffmpegLib.length()}_${ffmpegLib.lastModified()}"
        if (!ffmpegDir.exists() || shouldUpdateFFmpeg(appContext, ffmpegVersion)) {
            FileUtils.deleteQuietly(ffmpegDir)
            ffmpegDir.mkdirs()
            try {
                unzip(ffmpegLib, ffmpegDir)
            } catch (e: Exception) {
                FileUtils.deleteQuietly(ffmpegDir)
                throw SiphonHelperException("failed to initialize ffmpeg", e)
            }
            updateFFmpeg(appContext, ffmpegVersion)
        }
    }

    private fun shouldUpdateFFmpeg(appContext: Context, version: String): Boolean {
        return version != SharedPrefsHelper[appContext, ffmpegLibVersion]
    }

    private fun updateFFmpeg(appContext: Context, version: String) {
        update(appContext, ffmpegLibVersion, version)
    }

    @JvmStatic
    fun getFFmpegBinaryPath(appContext: Context): String {
        return File(appContext.applicationInfo.nativeLibraryDir, ffmpegBinName).absolutePath
    }

    @JvmStatic
    fun getFFprobeBinaryPath(appContext: Context): String {
        return File(appContext.applicationInfo.nativeLibraryDir, ffprobeBinName).absolutePath
    }

    @JvmStatic
    fun getLibDirPath(appContext: Context): String {
        val baseDir = File(appContext.noBackupFilesDir, baseName)
        return File(File(File(baseDir, packagesRoot), ffmpegDirName), "usr/lib").absolutePath
    }

    @JvmStatic
    fun getInstance() = this

    private const val baseName = "siphon-helper"
    private const val packagesRoot = "packages"
    private const val ffmpegDirName = "ffmpeg"
    private const val ffmpegBinName = "libffmpeg.so"
    private const val ffprobeBinName = "libffprobe.so"
    private const val ffmpegLibName = "libffmpeg.zip.so"
    private const val ffmpegLibVersion = "ffmpegLibVersion"
}