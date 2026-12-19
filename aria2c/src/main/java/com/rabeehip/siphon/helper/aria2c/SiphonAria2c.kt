package com.rabeehip.siphon.helper.aria2c

import android.content.Context
import com.rabeehip.siphon.helper.SiphonHelperException
import com.rabeehip.siphon.helper.common.SharedPrefsHelper
import com.rabeehip.siphon.helper.common.utils.ZipUtils
import org.apache.commons.io.FileUtils
import java.io.File

object SiphonAria2c {
    private var initialized = false
    private var binDir: File? = null

    @Synchronized
    fun init(appContext: Context) {
        if (initialized) return
        val baseDir = File(appContext.noBackupFilesDir, baseName)
        if (!baseDir.exists()) baseDir.mkdir()
        binDir = File(appContext.applicationInfo.nativeLibraryDir)
        val packagesDir = File(baseDir, packagesRoot)
        val aria2cDir = File(packagesDir, aria2cDirName)
        initAria2c(appContext, aria2cDir)
        initialized = true
    }

    private fun initAria2c(appContext: Context, aria2cDir: File) {
        val aria2cLib = File(binDir, aria2cLibName)
        if (!aria2cLib.exists()) {
            return
        }
        // using size of lib as version
        val aria2cSize = aria2cLib.length().toString()
        if (!aria2cDir.exists() || shouldUpdateAria2c(appContext, aria2cSize)) {
            FileUtils.deleteQuietly(aria2cDir)
            aria2cDir.mkdirs()
            try {
                ZipUtils.unzip(aria2cLib, aria2cDir)
            } catch (e: Exception) {
                FileUtils.deleteQuietly(aria2cDir)
                throw SiphonHelperException("failed to initialize", e)
            }
            updateAria2c(appContext, aria2cSize)
        }
    }

    private fun shouldUpdateAria2c(appContext: Context, version: String): Boolean {
        return version != SharedPrefsHelper.get(appContext, aria2cLibVersion)
    }

    private fun updateAria2c(appContext: Context, version: String) {
        SharedPrefsHelper.update(appContext, aria2cLibVersion, version)
    }

    private const val baseName = "siphon-helper"
    private const val packagesRoot = "packages"
    private const val aria2cDirName = "aria2c"
    private const val aria2cLibName = "libaria2c.zip.so"
    private const val aria2cLibVersion = "aria2cLibVersion"

    @JvmStatic
    fun getOpenSslModulesPath(appContext: Context): String {
        val baseDir = File(appContext.noBackupFilesDir, baseName)
        return File(File(File(baseDir, packagesRoot), aria2cDirName), "usr/lib/ossl-modules").absolutePath
    }

    @JvmStatic
    fun getDhtFilePath(appContext: Context): String {
        val cacheDir = File(appContext.cacheDir, "siphon-aria2")
        if (!cacheDir.exists()) cacheDir.mkdirs()
        return File(cacheDir, "dht.dat").absolutePath
    }

    @JvmStatic
    fun buildDefaultEnvironment(appContext: Context): Map<String, String> {
        val baseDir = File(appContext.noBackupFilesDir, baseName)
        val packagesDir = File(baseDir, packagesRoot)
        val aria2cDir = File(packagesDir, aria2cDirName)
        val pythonDir = File(packagesDir, "python")
        val cacheDir = File(appContext.cacheDir, "siphon-aria2")
        if (!cacheDir.exists()) cacheDir.mkdirs()
        return mapOf(
            "LD_LIBRARY_PATH" to "${aria2cDir.absolutePath}/usr/lib:${pythonDir.absolutePath}/usr/lib",
            "OPENSSL_MODULES" to "${aria2cDir.absolutePath}/usr/lib/ossl-modules",
            "SSL_CERT_FILE" to "${pythonDir.absolutePath}/usr/etc/tls/cert.pem",
            "HOME" to cacheDir.absolutePath,
            "XDG_CACHE_HOME" to cacheDir.absolutePath,
            "XDG_CONFIG_HOME" to baseDir.absolutePath,
            "TMPDIR" to appContext.cacheDir.absolutePath,
        )
    }

    @JvmStatic
    fun getInstance() = this
}