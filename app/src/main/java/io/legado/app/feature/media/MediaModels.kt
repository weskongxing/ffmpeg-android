package io.legado.app.feature.media

import kotlinx.serialization.Serializable

internal enum class FormatGroup { VIDEO, AUDIO, IMAGE }

@Serializable
internal enum class OutputFormat(
    val extension: String, val mime: String, val multiplexer: String,
    val group: FormatGroup = FormatGroup.VIDEO, val encoder: String? = null,
    val fixedVideoEncoder: String? = null, val lossless: Boolean = false,
) {
    MP4("mp4", "video/mp4", "mp4"), MKV("mkv", "video/x-matroska", "matroska"),
    WEBM("webm", "video/webm", "webm", encoder = "libopus", fixedVideoEncoder = "libvpx-vp9"),
    MOV("mov", "video/quicktime", "mov"), M4V("m4v", "video/mp4", "ipod"),
    GP3("3gp", "video/3gpp", "3gp"), GP2("3g2", "video/3gpp2", "3g2"),
    AVI("avi", "video/x-msvideo", "avi", encoder = "libmp3lame", fixedVideoEncoder = "mpeg4"),
    FLV("flv", "video/x-flv", "flv"), TS("ts", "video/mp2t", "mpegts"), M2TS("m2ts", "video/mp2t", "mpegts"),
    MPG("mpg", "video/mpeg", "mpeg", encoder = "mp2", fixedVideoEncoder = "mpeg2video"),
    VOB("vob", "video/mpeg", "vob", encoder = "ac3", fixedVideoEncoder = "mpeg2video"),
    WMV("wmv", "video/x-ms-wmv", "asf", encoder = "wmav2", fixedVideoEncoder = "wmv2"),
    OGV("ogv", "video/ogg", "ogg", encoder = "libvorbis", fixedVideoEncoder = "libtheora"),
    MXF("mxf", "application/mxf", "mxf", encoder = "pcm_s16le", fixedVideoEncoder = "mpeg2video", lossless = true),
    NUT("nut", "video/x-nut", "nut"), F4V("f4v", "video/mp4", "f4v"),
    H264("h264", "video/h264", "h264", fixedVideoEncoder = "libx264"),
    HEVC("hevc", "video/h265", "hevc", fixedVideoEncoder = "libx265"),
    MP3("mp3", "audio/mpeg", "mp3", FormatGroup.AUDIO, "libmp3lame"),
    M4A("m4a", "audio/mp4", "ipod", FormatGroup.AUDIO, "aac"),
    WAV("wav", "audio/wav", "wav", FormatGroup.AUDIO, "pcm_s16le", lossless = true),
    FLAC("flac", "audio/flac", "flac", FormatGroup.AUDIO, "flac", lossless = true),
    AAC("aac", "audio/aac", "adts", FormatGroup.AUDIO, "aac"),
    OGG("ogg", "audio/ogg", "ogg", FormatGroup.AUDIO, "libvorbis"),
    OPUS("opus", "audio/ogg", "opus", FormatGroup.AUDIO, "libopus"),
    AIFF("aiff", "audio/aiff", "aiff", FormatGroup.AUDIO, "pcm_s16be", lossless = true),
    CAF("caf", "audio/x-caf", "caf", FormatGroup.AUDIO, "pcm_s16le", lossless = true),
    AU("au", "audio/basic", "au", FormatGroup.AUDIO, "pcm_s16be", lossless = true),
    WMA("wma", "audio/x-ms-wma", "asf", FormatGroup.AUDIO, "wmav2"),
    MKA("mka", "audio/x-matroska", "matroska", FormatGroup.AUDIO, "flac", lossless = true),
    AC3("ac3", "audio/ac3", "ac3", FormatGroup.AUDIO, "ac3"),
    EAC3("eac3", "audio/eac3", "eac3", FormatGroup.AUDIO, "eac3"),
    MP2("mp2", "audio/mpeg", "mp2", FormatGroup.AUDIO, "mp2"),
    AMR("amr", "audio/amr", "amr", FormatGroup.AUDIO, "libopencore_amrnb"),
    SPX("spx", "audio/ogg", "spx", FormatGroup.AUDIO, "libspeex"),
    TTA("tta", "audio/x-tta", "tta", FormatGroup.AUDIO, "tta", lossless = true),
    WV("wv", "audio/wavpack", "wv", FormatGroup.AUDIO, "wavpack", lossless = true),
    APTX("aptx", "audio/aptx", "aptx", FormatGroup.AUDIO, "aptx"),
    SBC("sbc", "audio/sbc", "sbc", FormatGroup.AUDIO, "sbc"),
    VOC("voc", "audio/x-voc", "voc", FormatGroup.AUDIO, "pcm_u8", lossless = true),
    GIF("gif", "image/gif", "gif", FormatGroup.IMAGE, "gif"),
    JPG("jpg", "image/jpeg", "image2", FormatGroup.IMAGE, "mjpeg"),
    PNG("png", "image/png", "image2", FormatGroup.IMAGE, "png"),
    APNG("apng", "image/apng", "apng", FormatGroup.IMAGE, "apng"),
    WEBP("webp", "image/webp", "webp", FormatGroup.IMAGE, "libwebp"),
    BMP("bmp", "image/bmp", "image2", FormatGroup.IMAGE, "bmp"),
    TIFF("tiff", "image/tiff", "image2", FormatGroup.IMAGE, "tiff"),
    TGA("tga", "image/x-tga", "image2", FormatGroup.IMAGE, "targa"),
    JP2("jp2", "image/jp2", "image2", FormatGroup.IMAGE, "jpeg2000"),
    AVIF("avif", "image/avif", "avif", FormatGroup.IMAGE, "libaom-av1"),
    ICO("ico", "image/x-icon", "ico", FormatGroup.IMAGE, "png"),
    EXR("exr", "image/x-exr", "image2", FormatGroup.IMAGE, "exr"),
    DPX("dpx", "image/x-dpx", "image2", FormatGroup.IMAGE, "dpx"),
    PCX("pcx", "image/x-pcx", "image2", FormatGroup.IMAGE, "pcx"),
    PPM("ppm", "image/x-portable-pixmap", "image2", FormatGroup.IMAGE, "ppm"),
    PGM("pgm", "image/x-portable-graymap", "image2", FormatGroup.IMAGE, "pgm"),
    PBM("pbm", "image/x-portable-bitmap", "image2", FormatGroup.IMAGE, "pbm"),
    QOI("qoi", "image/qoi", "image2", FormatGroup.IMAGE, "qoi");

    val video get() = group == FormatGroup.VIDEO
    val image get() = group == FormatGroup.IMAGE
    val allowsAudio get() = this != H264 && this != HEVC && !image
    val lossyAudio get() = allowsAudio && !lossless
    val userVideoCodec get() = this in listOf(MP4, MKV, MOV, M4V, TS, M2TS, NUT)
    val advancedQuality get() = userVideoCodec || this in listOf(WEBM, H264, HEVC)
    val label get() = when (this) { GP3 -> "3GP"; GP2 -> "3G2"; else -> name }

    fun accepts(source: SourceMedia?): Boolean = source == null || when (group) {
        FormatGroup.VIDEO -> source.video
        FormatGroup.AUDIO -> source.audio
        FormatGroup.IMAGE -> source.video
    }
}

@Serializable
internal enum class MediaOperation { CONVERT, COMPRESS, EXTRACT, GIF, TRIM, SMOOTH, MERGE }

@Serializable
internal enum class VideoCodec(val label: String, val software: String, val hardware: String?) {
    AVC("H.264", "libx264", "h264_mediacodec"), HEVC("H.265", "libx265", "hevc_mediacodec"),
    VP9("VP9", "libvpx-vp9", null),
}

@Serializable
internal data class SourceMedia(
    val uri: String,
    val name: String,
    val durationMs: Long = 0,
    val video: Boolean = false,
    val audio: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val videoIndex: Int = 0,
    val audioIndex: Int = 0,
    val still: Boolean = false,
)

@Serializable
internal data class CropRegion(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    val full get() = this == CropRegion()
}

@Serializable
internal data class MediaOptions(
    val codec: VideoCodec = VideoCodec.AVC,
    val quality: Int = 23,
    val videoKbps: Int = 0,
    val longEdge: Int = 0,
    val fps: Int = 0,
    val audioKbps: Int = 128,
    val startMs: Long = 0,
    val endMs: Long = 0,
    val crop: CropRegion = CropRegion(),
    val integratedLufs: Int = -16,
)

@Serializable
internal enum class JobStatus {
    QUEUED, RUNNING, SUCCEEDED, FAILED, CANCELLED, INTERRUPTED;

    val active get() = this == QUEUED || this == RUNNING
}

@Serializable
internal enum class JobError { INPUT, EXPORT, ENGINE, INTERRUPTED }

@Serializable
internal data class MediaJob(
    val id: String,
    val source: SourceMedia,
    val operation: MediaOperation,
    val format: OutputFormat,
    val options: MediaOptions,
    val directory: String?,
    val threads: Int,
    val hardware: Boolean,
    val created: Long = System.currentTimeMillis(),
    val status: JobStatus = JobStatus.QUEUED,
    val progress: Int? = null,
    val output: String? = null,
    val outputName: String? = null,
    val error: JobError? = null,
    val externalAudio: SourceMedia? = null,
) {
    val durationMs get() = if (options.endMs > options.startMs) options.endMs - options.startMs else source.durationMs
}

internal object MediaCommand {
    fun hardwareEligible(job: MediaJob): Boolean = job.hardware && job.format in listOf(OutputFormat.MP4, OutputFormat.MKV) &&
        job.options.videoKbps > 0 && job.options.codec.hardware != null

    fun arguments(job: MediaJob, input: String, output: String, hardware: Boolean, opus: String = "libopus", externalInput: String? = null): Array<String> {
        val options = job.options
        return buildList {
            addAll(listOf("-nostdin", "-loglevel", "info", "-y", "-protocol_whitelist", "file,pipe,fd,saf"))
            if (job.threads > 0) addAll(listOf("-threads", "${job.threads}", "-filter_threads", "${job.threads}", "-filter_complex_threads", "${job.threads}"))
            if (options.startMs > 0) addAll(listOf("-ss", seconds(options.startMs)))
            addAll(listOf("-i", input))
            if (job.externalAudio != null) {
                addAll(listOf("-protocol_whitelist", "file,pipe,fd,saf", "-i", requireNotNull(externalInput)))
            }
            if (options.endMs > options.startMs) addAll(listOf("-t", seconds(options.endMs - options.startMs)))
            if (job.format == OutputFormat.GIF && !job.source.still) {
                addAll(listOf("-filter_complex", "[0:${job.source.videoIndex}]fps=${options.fps.takeIf { it > 0 } ?: 12},scale=w='if(gte(iw,ih),min(iw,${options.longEdge.takeIf { it > 0 } ?: 480}),-1)':h='if(gte(iw,ih),-1,min(ih,${options.longEdge.takeIf { it > 0 } ?: 480}))':flags=lanczos,split[v1][v2];[v1]palettegen[p];[v2][p]paletteuse[gif]", "-map", "[gif]", "-an", "-loop", "0"))
            } else if (job.format.image) {
                addAll(listOf("-map", "0:${job.source.videoIndex}", "-frames:v", "1", "-an", "-c:v", requireNotNull(job.format.encoder)))
                if (job.format.multiplexer == "image2") addAll(listOf("-update", "1"))
                if (job.format == OutputFormat.ICO) addAll(listOf("-vf", "scale=256:256:force_original_aspect_ratio=decrease"))
            } else {
                if (job.format.video) {
                    addAll(listOf("-map", "0:${job.source.videoIndex}"))
                    val videoCodec = when (job.format) {
                        OutputFormat.WEBM -> VideoCodec.VP9
                        OutputFormat.HEVC -> VideoCodec.HEVC
                        else -> if (job.format.userVideoCodec) options.codec else VideoCodec.AVC
                    }
                    val encoder = if (hardware) requireNotNull(videoCodec.hardware) else job.format.fixedVideoEncoder ?: videoCodec.software
                    addAll(listOf("-c:v", encoder, "-pix_fmt", if (hardware) "nv12" else "yuv420p"))
                    if (!hardware) {
                        if (videoCodec == VideoCodec.VP9) addAll(listOf("-deadline", "good", "-cpu-used", "4"))
                        else if (encoder in listOf("libx264", "libx265")) addAll(listOf("-preset", "veryfast"))
                    }
                    if (options.videoKbps > 0) addAll(listOf("-b:v", "${options.videoKbps}k"))
                    else if (job.format.advancedQuality) {
                        addAll(listOf("-crf", "${options.quality}"))
                        if (videoCodec == VideoCodec.VP9) addAll(listOf("-b:v", "0"))
                    }
                    if (videoCodec == VideoCodec.HEVC && job.format == OutputFormat.MP4) addAll(listOf("-tag:v", "hvc1"))
                    val filters = buildList {
                        if (!options.crop.full) add(cropFilter(job.source, options.crop))
                        if (options.longEdge > 0) {
                            val limit = options.longEdge
                            add("scale=w='if(gte(iw,ih),min(iw,$limit),-2)':h='if(gte(iw,ih),-2,min(ih,$limit))':force_divisible_by=2")
                        }
                        val evenDimensions = "scale=trunc(iw/2)*2:trunc(ih/2)*2"
                        if (videoCodec == VideoCodec.VP9) {
                            // VP9 reserves its RGB colorspace for 4:4:4. This preset exports 4:2:0.
                            add("$evenDimensions:out_color_matrix=bt709:out_range=limited")
                            add("setparams=colorspace=bt709:range=limited")
                        } else add(evenDimensions)
                    }
                    addAll(listOf("-vf", filters.joinToString(",")))
                    if (options.fps > 0) addAll(listOf("-r", "${options.fps}"))
                } else add("-vn")
                val audio = job.externalAudio ?: job.source.takeIf { it.audio }
                if (job.format.allowsAudio && audio != null) {
                    val audioEncoder = (job.format.encoder ?: "aac").let { if (it == "libopus") opus else it }
                    val inputIndex = if (job.externalAudio == null) 0 else 1
                    addAll(listOf("-map", "$inputIndex:${audio.audioIndex}", "-c:a", audioEncoder))
                    if (audioEncoder == "opus") addAll(listOf("-strict", "experimental"))
                    if (job.format == OutputFormat.AMR) addAll(listOf("-ar", "8000", "-ac", "1", "-b:a", "12.2k"))
                    else if (job.format.lossyAudio) addAll(listOf("-b:a", "${options.audioKbps}k", "-ac", "2"))
                    if (job.externalAudio != null) addAll(listOf("-af", "apad", "-shortest"))
                    if (job.operation == MediaOperation.SMOOTH) {
                        addAll(listOf("-af", "loudnorm=I=${options.integratedLufs}:TP=-1.5:LRA=7", "-ar", "48000"))
                    }
                } else add("-an")
                if (job.format in listOf(OutputFormat.MP4, OutputFormat.M4A)) addAll(listOf("-movflags", "+faststart"))
            }
            if (job.format == OutputFormat.M2TS) addAll(listOf("-mpegts_m2ts_mode", "1"))
            if (job.threads > 0) addAll(listOf("-threads", "${job.threads}"))
            addAll(listOf("-f", job.format.multiplexer, output))
        }.toTypedArray()
    }

    private fun seconds(ms: Long) = "%d.%03d".format(java.util.Locale.ROOT, ms / 1000, ms % 1000)

    private fun cropFilter(source: SourceMedia, crop: CropRegion): String {
        val width = source.width.coerceAtLeast(2) / 2 * 2
        val height = source.height.coerceAtLeast(2) / 2 * 2
        val x = ((crop.left * width).toInt() / 2 * 2).coerceIn(0, width - 2)
        val y = ((crop.top * height).toInt() / 2 * 2).coerceIn(0, height - 2)
        val w = (((crop.right * width).toInt() - x) / 2 * 2).coerceIn(2, width - x)
        val h = (((crop.bottom * height).toInt() - y) / 2 * 2).coerceIn(2, height - y)
        return "crop=$w:$h:$x:$y"
    }
}
