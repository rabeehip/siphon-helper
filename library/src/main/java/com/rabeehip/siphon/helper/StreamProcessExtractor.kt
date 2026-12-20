package com.rabeehip.siphon.helper

import android.util.Log
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern

internal class StreamProcessExtractor(
    private val buffer: StringBuffer,
    private val stream: InputStream,
    private val callback: ((Float, Long, String) -> Unit)?
) : Thread() {
    private var progress = PERCENT
    private var eta = ETA

    init {
        start()
    }

    override fun run() {
        try {
            val input = BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8), BUFFER_SIZE)
            val currentLine = StringBuilder()
            var nextChar: Int
            var prevWasCR = false
            while (input.read().also { nextChar = it } != -1) {
                val ch = nextChar.toChar()
                buffer.append(ch)
                if (ch == '\r') {
                    if (callback != null) {
                        processOutputLine(currentLine.toString())
                    }
                    currentLine.setLength(0)
                    prevWasCR = true
                    continue
                }
                if (ch == '\n') {
                    if (!prevWasCR && callback != null) {
                        processOutputLine(currentLine.toString())
                    }
                    currentLine.setLength(0)
                    prevWasCR = false
                    continue
                }
                prevWasCR = false
                currentLine.append(ch)
            }
            if (currentLine.isNotEmpty() && callback != null) {
                processOutputLine(currentLine.toString())
            }
        } catch (e: IOException) {
            try {
                Log.e(TAG, "failed to read stream", e)
            } catch (_: RuntimeException) {
                // Ignore unmocked android.util.Log in JVM unit tests
            }
        }
    }

    private fun processOutputLine(line: String) {
        val parsedProgress = parseProgress(line)
        if (parsedProgress != null) {
            progress = parsedProgress
        }
        val parsedEta = parseEta(line)
        if (parsedEta != null) {
            eta = parsedEta
        }
        callback?.invoke(progress, eta, line)
    }

    companion object {
        private val TAG = StreamProcessExtractor::class.java.simpleName
        private const val BUFFER_SIZE = 8192
        private const val ETA: Long = -1
        private const val PERCENT = -1.0f

        private val pYtDlpProgress = Pattern.compile("\\[download\\]\\s+(\\d+(?:\\.\\d+)?)%")
        private val pYtDlpEta = Pattern.compile("ETA\\s+(?:(\\d+):)?(\\d+):(\\d+)")
        private val pAria2cProgress = Pattern.compile("\\[#[0-9a-fA-F]{6}\\b[^\\]]*\\((\\d+(?:\\.\\d+)?)%\\)")
        private val pAria2cEta = Pattern.compile("ETA:(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?")
        private val pFFmpeg = Pattern.compile("size=.*")

        internal fun parseProgress(line: String): Float? {
            val ytMatcher = pYtDlpProgress.matcher(line)
            if (ytMatcher.find()) {
                return ytMatcher.group(1)?.toFloatOrNull()
            }

            val ariaMatcher = pAria2cProgress.matcher(line)
            if (ariaMatcher.find()) {
                return ariaMatcher.group(1)?.toFloatOrNull()
            }

            if (pFFmpeg.matcher(line).find()) {
                return 99f
            }

            return null
        }

        internal fun parseEta(line: String): Long? {
            if (line.contains("[download]")) {
                val ytEta = pYtDlpEta.matcher(line)
                if (ytEta.find()) {
                    return convertToSeconds(ytEta.group(1), ytEta.group(2), ytEta.group(3))
                }
            }

            if (line.contains("[#")) {
                val ariaEta = pAria2cEta.matcher(line)
                if (ariaEta.find()) {
                    val h = ariaEta.group(1)
                    val m = ariaEta.group(2)
                    val s = ariaEta.group(3)
                    if (h != null || m != null || s != null) {
                        return convertToSeconds(h, m, s)
                    }
                }
            }

            return null
        }

        internal fun convertToSeconds(hours: String?, minutes: String?, seconds: String?): Long {
            val h = hours?.toLongOrNull() ?: 0L
            val m = minutes?.toLongOrNull() ?: 0L
            val s = seconds?.toLongOrNull() ?: 0L
            return h * 3600L + m * 60L + s
        }
    }
}