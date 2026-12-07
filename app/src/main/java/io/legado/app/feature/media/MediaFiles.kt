package io.legado.app.feature.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import org.json.JSONObject
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

internal class MediaFiles(private val context: Context) {
    private val resolver = context.contentResolver
    private val scratch = File(context.cacheDir, "transcode")
    private val recentLogs = File(context.filesDir, "ffmpeg-logs")

    fun temporary(job: MediaJob): File = File(scratch.apply { mkdirs() }, "${job.id}.${job.format.extension}")
    fun log(id: String): File = File(recentLogs.apply { mkdirs() }, "$id.log")
    fun clearTemporary(activeId: () -> String?): Int = scratch.listFiles().orEmpty().count {
        it.nameWithoutExtension != activeId() && it.isFile && it.delete()
    }

    fun displayName(uri: Uri): String = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')

    fun input(uri: Uri): String {
        require(uri.scheme == "content")
        resolver.openFileDescriptor(uri, "r")?.close() ?: throw IOException("Cannot open selected document")
        return FFmpegKitConfig.getSafParameterForRead(context, uri)
    }

    suspend fun importAndInspect(uri: Uri): SourceMedia = withContext(Dispatchers.IO) {
        val persistent = runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess
        if (persistent) return@withContext inspect(uri)
        val name = displayName(uri)
        val folder = File(context.filesDir, "imports").apply { mkdirs() }
        val extension = name.substringAfterLast('.', "").takeIf { it.matches(Regex("[a-zA-Z0-9]{1,8}")) } ?: "media"
        val local = File(folder, "${java.util.UUID.randomUUID()}.$extension")
        try {
            resolver.openInputStream(uri)?.use { stream ->
                local.outputStream().use { copy(stream, it) { false } }
            } ?: throw IOException("No readable file grant from the document provider")
            val localUri = FileProvider.getUriForFile(context, "${context.packageName}.exports", local)
            inspect(localUri, name)
        } catch (failure: Throwable) {
            local.delete()
            throw failure
        }
    }

    suspend fun inspect(uri: Uri, originalName: String? = null): SourceMedia = withContext(Dispatchers.IO) {
        val name = originalName ?: displayName(uri)
        val isImage = resolver.getType(uri)?.startsWith("image/") == true ||
            name.substringAfterLast('.', "").lowercase() in setOf("jpg", "jpeg", "png", "webp", "bmp", "tiff", "tif", "avif", "heic", "ico", "tga", "jp2", "qoi")
        val probe = FFprobeKit.executeWithArguments(arrayOf(
            "-v", "error", "-protocol_whitelist", "file,pipe,fd,saf", "-show_format", "-show_streams", "-of", "json", input(uri),
        ))
        check(ReturnCode.isSuccess(probe.returnCode)) { probe.output.orEmpty().trim() }
        val media = parseProbe(uri.toString(), name, JSONObject(probe.output))
        media.copy(still = isImage && media.durationMs == 0L)
    }

    fun directoryName(uri: String): String? = DocumentFile.fromTreeUri(context, Uri.parse(uri))?.name

    suspend fun publish(job: MediaJob, file: File, isCancelled: () -> Boolean): Pair<String, String> {
        val base = job.source.name.substringBeforeLast('.').replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim().take(100).ifBlank { "media" }
        val name = "$base-${job.operation.name.lowercase()}-${job.id.take(8)}.${job.format.extension}"
        val directory = job.directory
        if (directory == null && Build.VERSION.SDK_INT < 29) {
            val folder = File(context.filesDir, "exports").apply { mkdirs() }
            val target = File(folder, name)
            try {
                target.outputStream().use { output -> file.inputStream().use { copy(it, output, isCancelled) } }
            } catch (error: Throwable) {
                target.delete()
                throw error
            }
            return FileProvider.getUriForFile(context, "${context.packageName}.exports", target).toString() to name
        }
        val document = directory?.let {
            val folder = DocumentFile.fromTreeUri(context, Uri.parse(it))
            check(folder?.canWrite() == true) { "Output directory permission is missing" }
            folder.createFile(job.format.mime, name) ?: throw IOException("Cannot create output document")
        }
        val uri = document?.uri ?: resolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, job.format.mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/FFmpeg")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            },
        ) ?: throw IOException("Cannot create output in Downloads")
        try {
            resolver.openOutputStream(uri, "w")?.use { output ->
                file.inputStream().use { copy(it, output, isCancelled) }
            } ?: throw IOException("Cannot write output")
            if (document == null) {
                check(resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) == 1)
            }
            return uri.toString() to (document?.name ?: runCatching { displayName(uri) }.getOrNull() ?: name)
        } catch (error: Throwable) {
            runCatching { if (document != null) document.delete() else resolver.delete(uri, null, null) }
            throw error
        }
    }

    private suspend fun copy(input: java.io.InputStream, output: java.io.OutputStream, isCancelled: () -> Boolean) {
        val buffer = ByteArray(128 * 1024)
        while (true) {
            currentCoroutineContext().ensureActive()
            if (isCancelled()) throw kotlinx.coroutines.CancellationException("Export cancelled")
            val count = input.read(buffer)
            if (count == -1) break
            output.write(buffer, 0, count)
        }
    }
}

internal fun parseProbe(uri: String, name: String, json: JSONObject): SourceMedia {
    val streams = json.getJSONArray("streams")
    val tracks = (0 until streams.length()).map { streams.getJSONObject(it) }
    val video = tracks.firstOrNull {
        it.optString("codec_type") == "video" && it.optJSONObject("disposition")?.optInt("attached_pic") != 1
    }
    val audio = tracks.firstOrNull { it.optString("codec_type") == "audio" }
    require(video != null || audio != null) { "No supported media tracks" }
    fun JSONObject.duration() = optString("duration").toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    val duration = json.optJSONObject("format")?.duration() ?: listOfNotNull(video?.duration(), audio?.duration()).maxOrNull() ?: 0.0
    val sideData = video?.optJSONArray("side_data_list")
    val rotation = sideData?.let { list ->
        (0 until list.length()).firstNotNullOfOrNull { list.optJSONObject(it)?.optString("rotation")?.toDoubleOrNull() }
    } ?: video?.optJSONObject("tags")?.optString("rotate")?.toDoubleOrNull() ?: 0.0
    val swap = kotlin.math.abs(rotation.roundToLong() % 180) == 90L
    return SourceMedia(uri, name, (duration * 1000).roundToLong(), video != null, audio != null,
        video?.optInt(if (swap) "height" else "width") ?: 0, video?.optInt(if (swap) "width" else "height") ?: 0,
        video?.optInt("index") ?: 0, audio?.optInt("index") ?: 0)
}
