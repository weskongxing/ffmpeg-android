package io.legado.app.feature.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCommandTest {
    private val source = SourceMedia("content://local/example", "Example.mp4", 8_000, true, true,
        width = 540, height = 960, videoIndex = 1, audioIndex = 3)

    private fun job(format: OutputFormat, operation: MediaOperation, options: MediaOptions = MediaOptions()) =
        MediaJob("test", source, operation, format, options, null, threads = 2, hardware = true)

    @Test
    fun webmDoesNotTag420FramesAsRgb() {
        val args = MediaCommand.arguments(job(OutputFormat.WEBM, MediaOperation.CONVERT), "test", "result.webm", false)
        val videoFilters = args[args.indexOf("-vf") + 1]
        assertTrue(videoFilters.contains("setparams=colorspace=bt709:range=limited"))
        assertTrue(args.contains("yuv420p"))
        assertTrue(args.contains("libvpx-vp9"))
    }

    @Test
    fun trimUsesSourceTrackIndexAndEvenCropBounds() {
        val options = MediaOptions(startMs = 2_523, endMs = 8_000, crop = CropRegion(top = .08207848f))
        val args = MediaCommand.arguments(job(OutputFormat.MP4, MediaOperation.TRIM, options), "test", "result.mp4", false)
        assertTrue(args.toList().windowed(2).contains(listOf("-ss", "2.523")))
        assertTrue(args.toList().windowed(2).contains(listOf("-t", "5.477")))
        assertTrue(args.toList().windowed(2).contains(listOf("-map", "0:1")))
        assertTrue(args[args.indexOf("-vf") + 1].startsWith("crop=540:882:0:78,"))
    }

    @Test
    fun hardwareEncodingRequiresAnExplicitBitrate() {
        assertFalse(MediaCommand.hardwareEligible(job(OutputFormat.MP4, MediaOperation.CONVERT)))
        val bitrate = MediaOptions(codec = VideoCodec.HEVC, videoKbps = 1_500)
        assertTrue(MediaCommand.hardwareEligible(job(OutputFormat.MP4, MediaOperation.CONVERT, bitrate)))
        assertFalse(MediaCommand.hardwareEligible(job(OutputFormat.WEBM, MediaOperation.CONVERT, bitrate)))
    }
}
