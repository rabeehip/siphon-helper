package com.rabeehip.siphon.helper

import android.content.Context
import android.os.Build
import com.fasterxml.jackson.databind.ObjectMapper
import com.rabeehip.siphon.helper.common.SharedPrefsHelper
import com.rabeehip.siphon.helper.common.SharedPrefsHelper.update
import com.rabeehip.siphon.helper.common.utils.ZipUtils.unzip
import com.rabeehip.siphon.helper.mapper.VideoInfo
import org.apache.commons.io.FileUtils
import java.io.File
import java.io.IOException
import java.util.Collections
import kotlin.collections.set

object SiphonHelper {
    @Volatile
    private var initialized = false
    private var pythonPath: File? = null
    private var ffmpegPath: File? = null
    private var quickJsPath: File? = null
    private var ytdlpPath: File? = null
    private var binDir: File? = null
    private var ENV_LD_LIBRARY_PATH: String? = null
    private var ENV_SSL_CERT_FILE: String? = null
    private var ENV_OPENSSL_MODULES: String? = null
    private var ENV_PYTHONHOME: String? = null
    private var ENV_ARIA2_DIR: String = ""
    private var TMPDIR: String = ""
    private var ENV_XDG_CONFIG_HOME: String = ""
    private val idProcessMap = Collections.synchronizedMap(HashMap<String, Process>())

    @Synchronized
    @Throws(SiphonHelperException::class)
    fun init(appContext: Context) {
        if (initialized) return
        val baseDir = File(appContext.noBackupFilesDir, baseName)
        if (!baseDir.exists()) baseDir.mkdirs()
        val packagesDir = File(baseDir, packagesRoot)
        val resolvedBinDir = File(appContext.applicationInfo.nativeLibraryDir)
        binDir = resolvedBinDir
        pythonPath = File(resolvedBinDir, pythonBinName)
        ffmpegPath = File(resolvedBinDir, ffmpegBinName)
        quickJsPath = File(resolvedBinDir, quickJsBinName)
        val pythonDir = File(packagesDir, pythonDirName)
        val ffmpegDir = File(packagesDir, ffmpegDirName)
        val aria2cDir = File(packagesDir, aria2cDirName)
        val aria2RuntimeDir = File(baseDir, aria2cRuntimeDirName)
        if (!aria2RuntimeDir.exists()) aria2RuntimeDir.mkdirs()
        val ytdlpDir = File(baseDir, ytdlpDirName)
        ytdlpPath = File(ytdlpDir, ytdlpBin)
        ENV_LD_LIBRARY_PATH = listOf(
            "${pythonDir.absolutePath}/usr/lib",
            "${ffmpegDir.absolutePath}/usr/lib",
            "${aria2cDir.absolutePath}/usr/lib",
            resolvedBinDir.absolutePath
        ).joinToString(":")
        ENV_SSL_CERT_FILE = "${pythonDir.absolutePath}/usr/etc/tls/cert.pem"
        ENV_OPENSSL_MODULES = "${aria2cDir.absolutePath}/usr/lib/ossl-modules"
        ENV_PYTHONHOME = "${pythonDir.absolutePath}/usr"
        ENV_ARIA2_DIR = aria2RuntimeDir.absolutePath
        TMPDIR = appContext.cacheDir.absolutePath
        ENV_XDG_CONFIG_HOME = baseDir.absolutePath
        initPython(appContext, pythonDir)
        initYtDlp(appContext, ytdlpDir)
        initialized = true
    }

    fun isInitialized(): Boolean = initialized

    @Throws(SiphonHelperException::class)
    fun initYtDlp(appContext: Context, ytdlpDir: File) {
        if (!ytdlpDir.exists()) ytdlpDir.mkdirs()
        val ytdlpBinary = File(ytdlpDir, ytdlpBin)
        val bundledSize = try {
            appContext.resources.openRawResourceFd(R.raw.ytdlp).use { it.length.toString() }
        } catch (_: Exception) {
            null
        }
        val hasUserUpdatedEngine = !SiphonEngineUpdater.version(appContext).isNullOrEmpty()
        val bundledChanged = bundledSize != null &&
            !hasUserUpdatedEngine &&
            bundledSize != SharedPrefsHelper[appContext, bundledYtdlpSizeKey]

        if (!ytdlpBinary.exists() || bundledChanged) {
            try {
                appContext.resources.openRawResource(R.raw.ytdlp).use { inputStream ->
                    FileUtils.copyInputStreamToFile(inputStream, ytdlpBinary)
                }
                if (bundledSize != null) {
                    update(appContext, bundledYtdlpSizeKey, bundledSize)
                }
            } catch (e: Exception) {
                FileUtils.deleteQuietly(ytdlpDir)
                throw SiphonHelperException("failed to initialize yt-dlp", e)
            }
        }
    }

    @Throws(SiphonHelperException::class)
    fun initPython(appContext: Context, pythonDir: File) {
        val pythonLib = File(binDir, pythonLibName)
        if (!pythonLib.exists()) {
            throw SiphonHelperException("Python native library archive not found: ${pythonLib.absolutePath}")
        }
        val pythonVersion = "${pythonLib.length()}_${pythonLib.lastModified()}"
        if (!pythonDir.exists() || shouldUpdatePython(appContext, pythonVersion)) {
            FileUtils.deleteQuietly(pythonDir)
            pythonDir.mkdirs()
            try {
                unzip(pythonLib, pythonDir)
            } catch (e: Exception) {
                FileUtils.deleteQuietly(pythonDir)
                throw SiphonHelperException("failed to initialize python", e)
            }
            updatePython(appContext, pythonVersion)
        }
    }

    private fun shouldUpdatePython(appContext: Context, version: String): Boolean {
        return version != SharedPrefsHelper[appContext, pythonLibVersion]
    }

    private fun updatePython(appContext: Context, version: String) {
        update(appContext, pythonLibVersion, version)
    }

    private fun assertInit() {
        check(initialized) { "instance not initialized" }
    }

    @Throws(SiphonHelperException::class, InterruptedException::class, CanceledException::class)
    fun getInfo(url: String): VideoInfo {
        val request = SiphonRequest(url)
        return getInfo(request)
    }

    @Throws(SiphonHelperException::class, InterruptedException::class, CanceledException::class)
    fun getInfo(request: SiphonRequest): VideoInfo {
        if (!request.hasOption("--dump-json")) {
            request.addOption("--dump-json")
        }
        val response = execute(request, null, null)
        val videoInfo: VideoInfo = try {
            objectMapper.readValue(response.out, VideoInfo::class.java)
        } catch (e: IOException) {
            throw SiphonHelperException("Unable to parse video information", e)
        } ?: throw SiphonHelperException("Failed to fetch video information")
        return videoInfo
    }

    private fun ignoreErrors(request: SiphonRequest, out: String): Boolean {
        return request.hasOption("--dump-json") && out.isNotEmpty() && request.hasOption("--ignore-errors")
    }

    fun getActiveProcessIds(): Set<String> {
        synchronized(idProcessMap) {
            return HashSet(idProcessMap.keys)
        }
    }

    fun destroyAllProcesses(): Int {
        var count = 0
        for (id in getActiveProcessIds()) {
            if (destroyProcessById(id)) count++
        }
        return count
    }

    fun destroyProcessById(id: String): Boolean {
        val process = idProcessMap.remove(id) ?: return false
        val alive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            process.isAlive
        } else {
            true
        }
        if (alive) {
            process.destroy()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && process.isAlive) {
                process.destroyForcibly()
            }
            return true
        }
        return false
    }

    class CanceledException : Exception()

    @Throws(SiphonHelperException::class, InterruptedException::class, CanceledException::class)
    fun execute(
        request: SiphonRequest,
        processId: String? = null,
        callback: ((Float, Long, String) -> Unit)? = null
    ): SiphonResponse {
        return executeImpl(request, processId, false, callback)
    }

    @JvmOverloads
    @Throws(SiphonHelperException::class, InterruptedException::class, CanceledException::class)
    fun execute(
        request: SiphonRequest,
        processId: String? = null,
        redirectErrorStream: Boolean = false,
        callback: ((Float, Long, String) -> Unit)? = null
    ): SiphonResponse {
        return executeImpl(request, processId, redirectErrorStream, callback)
    }

    @Throws(SiphonHelperException::class, InterruptedException::class, CanceledException::class)
    private fun executeImpl(
        request: SiphonRequest,
        processId: String? = null,
        redirectErrorStream: Boolean = false,
        callback: ((Float, Long, String) -> Unit)? = null
    ): SiphonResponse {
        assertInit()
        if (processId != null && idProcessMap.containsKey(processId)) {
            throw SiphonHelperException("Process ID already exists")
        }

        // Build effective arguments without mutating the caller's SiphonRequest
        val originalArgs = request.buildCommand()
        val extraArgs = ArrayList<String>()

        if ((!request.hasOption("--cache-dir") || request.getOption("--cache-dir") == null) &&
            !request.hasOption("--no-cache-dir")
        ) {
            extraArgs.add("--no-cache-dir")
        }

        if (originalArgs.any { it == "libaria2c.so" || it.endsWith("/libaria2c.so") }) {
            extraArgs.add("--external-downloader-args")
            extraArgs.add("aria2c:--summary-interval=1")
            extraArgs.add("--external-downloader-args")
            extraArgs.add("aria2c:--ca-certificate=$ENV_SSL_CERT_FILE")
            if (ENV_ARIA2_DIR.isNotEmpty() && originalArgs.none { it.contains("--dht-file-path") }) {
                extraArgs.add("--external-downloader-args")
                extraArgs.add("aria2c:--dht-file-path=$ENV_ARIA2_DIR/dht.dat")
                extraArgs.add("--external-downloader-args")
                extraArgs.add("aria2c:--dht-file-path6=$ENV_ARIA2_DIR/dht6.dat")
            }
        }

        if (!request.hasOption("--js-runtimes")) {
            extraArgs.add("--js-runtimes")
            extraArgs.add("quickjs:${quickJsPath!!.absolutePath}")
        }

        /* Set ffmpeg location, See https://github.com/xibr/ytdlp-lazy/issues/1 */
        if (!request.hasOption("--ffmpeg-location")) {
            extraArgs.add("--ffmpeg-location")
            extraArgs.add(ffmpegPath!!.absolutePath)
        }

        val outBuffer = StringBuffer() // stdout
        val errBuffer = StringBuffer() // stderr
        val startTime = System.currentTimeMillis()
        val command: MutableList<String?> = ArrayList()
        command.add(pythonPath!!.absolutePath)
        command.add(ytdlpPath!!.absolutePath)
        command.addAll(extraArgs)
        command.addAll(originalArgs)

        val processBuilder = ProcessBuilder(command)
            .redirectErrorStream(redirectErrorStream)

        val resolvedPath = listOfNotNull(
            System.getenv("PATH")?.takeIf { it.isNotBlank() },
            binDir!!.absolutePath
        ).joinToString(":")

        processBuilder.environment().apply {
            this["LD_LIBRARY_PATH"] = ENV_LD_LIBRARY_PATH
            this["SSL_CERT_FILE"] = ENV_SSL_CERT_FILE
            this["OPENSSL_MODULES"] = ENV_OPENSSL_MODULES
            this["PATH"] = resolvedPath
            this["PYTHONHOME"] = ENV_PYTHONHOME
            this["HOME"] = ENV_ARIA2_DIR.ifEmpty { ENV_PYTHONHOME }
            this["TMPDIR"] = TMPDIR
            this["XDG_CACHE_HOME"] = TMPDIR
            this["XDG_CONFIG_HOME"] = ENV_XDG_CONFIG_HOME
        }

        val process: Process = try {
            processBuilder.start()
        } catch (e: IOException) {
            throw SiphonHelperException(e)
        }
        if (processId != null) {
            idProcessMap[processId] = process
        }

        val exitCode: Int = try {
            val stdOutProcessor = StreamProcessExtractor(outBuffer, process.inputStream, callback)
            val stdErrProcessor = StreamGobbler(errBuffer, process.errorStream)
            stdOutProcessor.join()
            stdErrProcessor.join()
            process.waitFor()
        } catch (e: InterruptedException) {
            process.destroy()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && process.isAlive) {
                process.destroyForcibly()
            }
            if (processId != null) idProcessMap.remove(processId)
            throw e
        }

        val out = outBuffer.toString()
        val err = errBuffer.toString()
        try {
            if (exitCode != 0) {
                if (processId != null && !idProcessMap.containsKey(processId)) {
                    throw CanceledException()
                }
                if (!ignoreErrors(request, out)) {
                    throw SiphonHelperException(err)
                }
            }
        } finally {
            if (processId != null) idProcessMap.remove(processId)
        }

        val elapsedTime = System.currentTimeMillis() - startTime
        return SiphonResponse(command, exitCode, elapsedTime, out, err)
    }

    @Synchronized
    @Throws(SiphonHelperException::class)
    fun updateEngine(
        appContext: Context,
        updateChannel: UpdateChannel = UpdateChannel.STABLE
    ): UpdateStatus? {
        assertInit()
        return try {
            SiphonEngineUpdater.update(appContext, updateChannel)
        } catch (e: IOException) {
            throw SiphonHelperException("failed to update yt-dlp engine", e)
        }
    }

    fun version(appContext: Context?): String? {
        return SiphonEngineUpdater.version(appContext)
    }

    fun versionName(appContext: Context?): String? {
        return SiphonEngineUpdater.versionName(appContext)
    }

    enum class UpdateStatus {
        DONE, ALREADY_UP_TO_DATE
    }

    open class UpdateChannel(val apiUrl: String) {
        object STABLE : UpdateChannel("https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest")
        object NIGHTLY :
            UpdateChannel("https://api.github.com/repos/yt-dlp/yt-dlp-nightly-builds/releases/latest")
        object MASTER :
            UpdateChannel("https://api.github.com/repos/yt-dlp/yt-dlp-master-builds/releases/latest")

        companion object {
            @JvmField
            val _STABLE: STABLE = STABLE

            @JvmField
            val _NIGHTLY: NIGHTLY = NIGHTLY

            @JvmField
            val _MASTER: MASTER = MASTER
        }
    }

    const val baseName = "siphon-helper"
    private const val packagesRoot = "packages"
    private const val pythonBinName = "libpython.so"
    private const val pythonLibName = "libpython.zip.so"
    private const val pythonDirName = "python"
    private const val ffmpegDirName = "ffmpeg"
    private const val ffmpegBinName = "libffmpeg.so"
    private const val quickJsBinName = "libqjs.so"
    private const val aria2cDirName = "aria2c"
    private const val aria2cRuntimeDirName = "siphon-aria2"
    const val ytdlpDirName = "yt-dlp"
    const val ytdlpBin = "yt-dlp"
    private const val pythonLibVersion = "pythonLibVersion"
    private const val bundledYtdlpSizeKey = "bundledYtdlpSize"
    val objectMapper = ObjectMapper()

    @JvmStatic
    fun getInstance() = this
}