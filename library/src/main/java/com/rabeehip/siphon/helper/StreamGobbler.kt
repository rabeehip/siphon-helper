package com.rabeehip.siphon.helper

import android.util.Log
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

internal class StreamGobbler(private val buffer: StringBuffer, private val stream: InputStream) :
    Thread() {
    init {
        start()
    }

    override fun run() {
        try {
            val reader = BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8), BUFFER_SIZE)
            val chunk = CharArray(BUFFER_SIZE)
            var charsRead: Int
            while (reader.read(chunk).also { charsRead = it } != -1) {
                buffer.append(chunk, 0, charsRead)
            }
        } catch (e: IOException) {
            try {
                Log.e(TAG, "failed to read stream", e)
            } catch (_: RuntimeException) {
                // Ignore unmocked android.util.Log in JVM unit tests
            }
        }
    }

    companion object {
        private val TAG = StreamGobbler::class.java.simpleName
        private const val BUFFER_SIZE = 8192
    }
}