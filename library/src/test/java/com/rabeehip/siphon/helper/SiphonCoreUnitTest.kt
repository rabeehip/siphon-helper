package com.rabeehip.siphon.helper

import com.rabeehip.siphon.helper.mapper.VideoInfo
import com.rabeehip.siphon.helper.mapper.VideoSubtitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class SiphonCoreUnitTest {

    @Test
    fun siphonOptionsBuildsInOrderAndSupportsRepeatedFlags() {
        val options = SiphonOptions()
            .addOption("--no-mtime")
            .addOption("-f", "bestvideo+bestaudio")
            .addOption("--retries", 5)
            .addOption("--external-downloader-args", "aria2c:-x 16")
            .addOption("--external-downloader-args", "aria2c:-s 16")

        assertTrue(options.hasOption("--no-mtime"))
        assertNull(options.getArgument("--no-mtime"))
        assertEquals("bestvideo+bestaudio", options.getArgument("-f"))
        assertEquals("5", options.getArgument("--retries"))
        assertEquals(listOf("aria2c:-x 16", "aria2c:-s 16"), options.getArguments("--external-downloader-args"))
        assertFalse(options.hasOption("--missing"))

        assertEquals(
            listOf(
                "--no-mtime",
                "-f", "bestvideo+bestaudio",
                "--retries", "5",
                "--external-downloader-args", "aria2c:-x 16",
                "--external-downloader-args", "aria2c:-s 16"
            ),
            options.buildOptions()
        )
    }

    @Test
    fun siphonRequestPlacesOptionsBeforeCustomCommandsAndUrls() {
        val request = SiphonRequest(listOf("https://example.com/a", "https://example.com/b"))
            .addOption("-o", "%(title)s.%(ext)s")
            .addCommands(listOf("--downloader", "libaria2c.so"))

        assertEquals(
            listOf(
                "-o", "%(title)s.%(ext)s",
                "--downloader", "libaria2c.so",
                "https://example.com/a",
                "https://example.com/b"
            ),
            request.buildCommand()
        )
    }

    @Test
    fun streamProcessExtractorParsesYtDlpProgressAndEta() {
        val line1 = "[download]  45.2% of 100.00MiB at  2.50MiB/s ETA 00:22"
        assertEquals(45.2f, StreamProcessExtractor.parseProgress(line1)!!, 0.001f)
        assertEquals(22L, StreamProcessExtractor.parseEta(line1))

        val line2 = "[download] 100% of 15.23MiB in 00:00:05 at 3.05MiB/s"
        assertEquals(100f, StreamProcessExtractor.parseProgress(line2)!!, 0.001f)
        assertNull(StreamProcessExtractor.parseEta(line2))

        val line3 = "[download]  12.5% of ~1.20GiB at 500.00KiB/s ETA 01:02:03"
        assertEquals(12.5f, StreamProcessExtractor.parseProgress(line3)!!, 0.001f)
        assertEquals(3723L, StreamProcessExtractor.parseEta(line3))
    }

    @Test
    fun streamProcessExtractorParsesAria2cHoursMinutesSeconds() {
        val line1 = "[#840190 15MiB/6.0GiB(0%) CN:24 SD:14 DL:0.9MiB ETA:1h52m51s]"
        assertEquals(0f, StreamProcessExtractor.parseProgress(line1)!!, 0.001f)
        assertEquals(6771L, StreamProcessExtractor.parseEta(line1))

        val line2 = "[#840190 15MiB/6.0GiB(12.5%) CN:24 SD:14 DL:0.9MiB ETA:1h52m]"
        assertEquals(12.5f, StreamProcessExtractor.parseProgress(line2)!!, 0.001f)
        assertEquals(6720L, StreamProcessExtractor.parseEta(line2))

        val line3 = "[#abcdef 1MiB/2MiB(50%) CN:1 DL:1MiB ETA:45s]"
        assertEquals(50f, StreamProcessExtractor.parseProgress(line3)!!, 0.001f)
        assertEquals(45L, StreamProcessExtractor.parseEta(line3))
    }

    @Test
    fun streamProcessExtractorParsesFFmpegAndFlushesTrailingLine() {
        val output = "[download]  50.0% of 10MiB at 1MiB/s ETA 00:05\r\n" +
            "size=    5120kB time=00:00:10.00 bitrate=4194.3kbits/s\n" +
            "[download] 100% of 10MiB in 00:00:10"
        val buffer = StringBuffer()
        val events = ArrayList<Triple<Float, Long, String>>()
        val extractor = StreamProcessExtractor(
            buffer,
            ByteArrayInputStream(output.toByteArray(StandardCharsets.UTF_8))
        ) { progress, eta, line ->
            events.add(Triple(progress, eta, line))
        }
        extractor.join()

        assertEquals(output, buffer.toString())
        assertEquals(3, events.size)
        assertEquals(50.0f, events[0].first, 0.001f)
        assertEquals(5L, events[0].second)
        assertEquals(99.0f, events[1].first, 0.001f)
        assertEquals(100.0f, events[2].first, 0.001f)
    }

    @Test
    fun streamGobblerCapturesMultiChunkUtf8Stream() {
        val payload = "siphon-log-line-✓\n".repeat(1500)
        val buffer = StringBuffer()
        val gobbler = StreamGobbler(
            buffer,
            ByteArrayInputStream(payload.toByteArray(StandardCharsets.UTF_8))
        )
        gobbler.join()
        assertEquals(payload, buffer.toString())
    }

    @Test
    fun videoInfoDeserializesWithFloatsAndUnknownFields() {
        val json = """
            {
              "id": "abc123",
              "title": "Sample Video",
              "duration": 123.45,
              "view_count": 987654,
              "unknown_future_field": true,
              "formats": [
                {
                  "format_id": "251",
                  "ext": "webm",
                  "tbr": 128.75,
                  "abr": 128.4,
                  "fps": 29.97,
                  "filesize": 1048576
                }
              ]
            }
        """.trimIndent()

        val info = SiphonHelper.objectMapper.readValue(json, VideoInfo::class.java)
        assertNotNull(info)
        assertEquals("abc123", info.id)
        assertEquals("Sample Video", info.title)
        assertEquals(123, info.duration)
        assertEquals("987654", info.viewCount)
        assertEquals(1, info.formats?.size)
        assertEquals("251", info.formats?.get(0)?.formatId)
        assertEquals(1048576L, info.formats?.get(0)?.fileSize)
    }

    @Test
    fun versionHelpersHandleNullContextSafely() {
        assertNull(SiphonHelper.version(null))
        assertNull(SiphonHelper.versionName(null))
    }

    @Test
    fun videoSubtitleDeserializesFields() {
        val json = """{"ext":"vtt","url":"https://example.com/en.vtt","name":"English"}"""
        val sub = SiphonHelper.objectMapper.readValue(json, VideoSubtitle::class.java)
        assertEquals("vtt", sub.ext)
        assertEquals("https://example.com/en.vtt", sub.url)
        assertEquals("English", sub.name)
    }
}
