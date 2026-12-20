package com.rabeehip.siphon.helper

import android.content.Context
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ArrayNode
import com.rabeehip.siphon.helper.SiphonHelper.UpdateChannel
import com.rabeehip.siphon.helper.SiphonHelper.UpdateStatus
import com.rabeehip.siphon.helper.SiphonHelper.getInstance
import com.rabeehip.siphon.helper.common.SharedPrefsHelper
import com.rabeehip.siphon.helper.common.SharedPrefsHelper.update
import org.apache.commons.io.FileUtils
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal object SiphonEngineUpdater {
    private const val dlpBinaryName = "yt-dlp"
    private const val dlpVersionKey = "dlpVersion"
    private const val dlpVersionNameKey = "dlpVersionName"
    private const val USER_AGENT = "SiphonHelper"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val API_READ_TIMEOUT_MS = 15_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
    private const val MIN_VALID_BINARY_BYTES = 100_000L

    @Throws(IOException::class, SiphonHelperException::class)
    internal fun update(
        appContext: Context?,
        updateChannel: UpdateChannel = UpdateChannel.STABLE
    ): UpdateStatus {
        val context = requireNotNull(appContext) { "appContext must not be null" }
        val json = checkForUpdate(context, updateChannel)
            ?: return UpdateStatus.ALREADY_UP_TO_DATE
        val downloadUrl = getDownloadUrl(json)
        val file = download(context, downloadUrl)
        val ytdlpDir = getEngineDir(context)
        val binary = File(ytdlpDir, dlpBinaryName)
        try {
            validateDownloadedBinary(file)
            /* purge older version only after downloaded binary is verified */
            if (ytdlpDir.exists()) FileUtils.deleteDirectory(ytdlpDir)
            /* install newer version */
            ytdlpDir.mkdirs()
            FileUtils.copyFile(file, binary)
        } catch (e: Exception) {
            /* if something went wrong restore default version */
            if (!binary.exists()) {
                FileUtils.deleteQuietly(ytdlpDir)
                getInstance().initYtDlp(context, ytdlpDir)
            }
            if (e is SiphonHelperException) throw e
            throw SiphonHelperException(e)
        } finally {
            file.delete()
        }
        updateSharedPrefs(context, getTag(json), getName(json))
        return UpdateStatus.DONE
    }

    private fun validateDownloadedBinary(file: File) {
        if (!file.exists() || file.length() < MIN_VALID_BINARY_BYTES) {
            throw SiphonHelperException(
                "Downloaded yt-dlp binary is unexpectedly small (${file.length()} bytes)"
            )
        }
        val header = ByteArray(2)
        val read = FileInputStream(file).use { it.read(header) }
        val isZipApp = read == 2 && (
            (header[0] == '#'.code.toByte() && header[1] == '!'.code.toByte()) ||
                (header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte())
            )
        if (!isZipApp) {
            throw SiphonHelperException("Downloaded yt-dlp file is not a valid Python zipapp")
        }
    }

    private fun updateSharedPrefs(appContext: Context, tag: String, name: String) {
        update(appContext, dlpVersionKey, tag)
        update(appContext, dlpVersionNameKey, name)
    }

    @Throws(IOException::class)
    private fun checkForUpdate(appContext: Context, updateChannel: UpdateChannel): JsonNode? {
        val connection = (URL(updateChannel.apiUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = API_READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                throw IOException("GitHub API returned HTTP $status for ${updateChannel.apiUrl}")
            }
            val json = connection.inputStream.use { stream ->
                SiphonHelper.objectMapper.readTree(stream)
            }
            val newVersion = getTag(json)
            if (newVersion.isEmpty()) {
                throw IOException("GitHub release metadata missing tag_name")
            }
            val oldVersion = SharedPrefsHelper[appContext, dlpVersionKey]
            return if (newVersion == oldVersion) null else json
        } finally {
            connection.disconnect()
        }
    }

    private fun getTag(json: JsonNode): String {
        return json["tag_name"]?.asText().orEmpty()
    }

    private fun getName(json: JsonNode): String {
        return json["name"]?.asText().orEmpty()
    }

    @Throws(SiphonHelperException::class)
    private fun getDownloadUrl(json: JsonNode): String {
        val assets = json["assets"] as? ArrayNode
            ?: throw SiphonHelperException("Release metadata missing assets list")
        var downloadUrl = ""
        for (asset in assets) {
            if (SiphonHelper.ytdlpBin == asset["name"]?.asText()) {
                downloadUrl = asset["browser_download_url"]?.asText().orEmpty()
                break
            }
        }
        if (downloadUrl.isEmpty()) throw SiphonHelperException("unable to get download url")
        return downloadUrl
    }

    @Throws(IOException::class)
    private fun download(appContext: Context, url: String): File {
        val file = File.createTempFile(dlpBinaryName, null, appContext.cacheDir)
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = DOWNLOAD_READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                file.delete()
                throw IOException("Failed to download yt-dlp binary (HTTP $status)")
            }
            connection.inputStream.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            }
            return file
        } catch (e: IOException) {
            file.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    private fun getEngineDir(appContext: Context): File {
        val baseDir = File(appContext.noBackupFilesDir, SiphonHelper.baseName)
        return File(baseDir, SiphonHelper.ytdlpDirName)
    }

    fun version(appContext: Context?): String? {
        if (appContext == null) return null
        return SharedPrefsHelper[appContext, dlpVersionKey]
    }

    fun versionName(appContext: Context?): String? {
        if (appContext == null) return null
        return SharedPrefsHelper[appContext, dlpVersionNameKey]
    }
}