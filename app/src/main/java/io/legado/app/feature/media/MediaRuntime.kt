package io.legado.app.feature.media

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import android.util.AtomicFile
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.io.Writer
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal enum class ProgressStyle { NORMAL, LIVE }

@Serializable
internal data class MediaPreferences(
    val threads: Int = 0,
    val hardware: Boolean = true,
    val shortFirst: Boolean = false,
    val background: Boolean = true,
    val notificationStyle: ProgressStyle = ProgressStyle.NORMAL,
    val language: String = "",
    val directory: String? = null,
)

internal class MediaRuntime(private val context: Context) {
    val files = MediaFiles(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context.getSharedPreferences("media_settings", Context.MODE_PRIVATE)
    private val history = AtomicFile(File(context.filesDir, "media-jobs.json"))
    private val historyLock = Mutex()
    private val _preferences = MutableStateFlow(runCatching {
        json.decodeFromString<MediaPreferences>(prefs.getString("settings", "{}") ?: "{}")
    }.getOrDefault(MediaPreferences()))
    val preferences = _preferences.asStateFlow()
    private val _jobs = MutableStateFlow(runCatching {
        json.decodeFromString<List<MediaJob>>(history.readFully().decodeToString()).map {
            if (it.status == JobStatus.RUNNING) it.copy(status = JobStatus.INTERRUPTED, error = JobError.INTERRUPTED) else it
        }
    }.getOrDefault(emptyList()))
    val jobs = _jobs.asStateFlow()
    private val stopReason = AtomicReference<JobStatus?>(null)
    private var activeSession: Long? = null
    @Volatile private var activeId: String? = null
    private var queue: Job? = null
    private var visibleActivities = 0
    private var leaving: Job? = null
    private var foregroundService = false
    private var foregroundRequested = false
    val formatCapabilities = scope.async(start = CoroutineStart.LAZY) {
        runCatching { readFormatCapabilities() }.onFailure {
            android.util.Log.w("MediaRuntime", "Could not read FFmpeg capabilities", it)
        }.getOrNull()
    }
    private val libOpus by lazy {
        val encoders = FFmpegKit.executeWithArguments(arrayOf("-hide_banner", "-encoders")).output.orEmpty()
        if (Regex("\\blibopus\\b").containsMatchIn(encoders)) "libopus" else "opus"
    }

    fun updatePreferences(transform: (MediaPreferences) -> MediaPreferences) {
        val next = transform(_preferences.value)
        _preferences.value = next
        prefs.edit().putString("settings", json.encodeToString(next)).apply()
        if (visibleActivities > 0) startPending()
    }

    fun visible() {
        visibleActivities++
        leaving?.cancel()
    }

    fun hidden(changingConfigurations: Boolean) {
        visibleActivities = (visibleActivities - 1).coerceAtLeast(0)
        if (visibleActivities > 0 || changingConfigurations) return
        leaving = scope.launch {
            delay(500)
            if (visibleActivities == 0 && (!preferences.value.background || (!foregroundService && !foregroundRequested))) {
                interruptActive()
            }
        }
    }

    fun submit(source: SourceMedia, operation: MediaOperation, format: OutputFormat, options: MediaOptions, externalAudio: SourceMedia? = null) {
        val settings = preferences.value
        val job = MediaJob(UUID.randomUUID().toString(), source, operation, format, options, settings.directory,
            settings.threads, settings.hardware, externalAudio = externalAudio)
        mutate { listOf(job) + it }
        startPending()
    }

    fun retry(job: MediaJob) {
        if (job.status in listOf(JobStatus.FAILED, JobStatus.INTERRUPTED, JobStatus.CANCELLED)) {
            submit(job.source, job.operation, job.format, job.options, job.externalAudio)
        }
    }

    fun cancel(id: String) {
        if (id == activeId) stop(JobStatus.CANCELLED)
        else update(id) { if (it.status == JobStatus.QUEUED) it.copy(status = JobStatus.CANCELLED) else it }
    }

    fun removeHistory(id: String? = null) {
        val removed = _jobs.value.filter { !it.status.active && (id == null || it.id == id) }
        if (removed.isEmpty()) return
        val ids = removed.mapTo(hashSetOf()) { it.id }
        mutate(persist = false) { jobs -> jobs.filterNot { it.id in ids } }
        scope.launch {
            saveHistory()
            withContext(Dispatchers.IO) { ids.forEach { files.log(it).delete() } }
        }
    }

    private fun stop(status: JobStatus) {
        stopReason.compareAndSet(null, status)
        activeSession?.let(FFmpegKit::cancel)
    }

    fun interruptActive() {
        if (activeId != null) stop(JobStatus.INTERRUPTED)
    }

    fun startPending() {
        if (_jobs.value.none { it.status == JobStatus.QUEUED || it.status == JobStatus.RUNNING }) return
        if (!foregroundService && !foregroundRequested && visibleActivities > 0) {
            foregroundRequested = runCatching {
                ContextCompat.startForegroundService(context, Intent(context, MediaProcessingService::class.java))
            }.isSuccess
        }
        if (mayRun()) drain()
    }

    fun serviceStarted() {
        foregroundRequested = false
        foregroundService = true
        drain()
    }

    fun serviceStopped() {
        foregroundRequested = false
        foregroundService = false
        if (visibleActivities == 0) interruptActive()
    }

    private fun mayRun() = visibleActivities > 0 || (preferences.value.background && foregroundService)

    private fun drain() {
        if (queue?.isActive == true) return
        queue = scope.launch {
            try {
                while (mayRun()) {
                    val pending = _jobs.value.filter { it.status == JobStatus.QUEUED }.sortedBy { it.created }
                    val oldest = pending.firstOrNull() ?: break
                    val job = if (preferences.value.shortFirst && System.currentTimeMillis() - oldest.created < 120_000) {
                        pending.minBy { it.durationMs.takeIf { duration -> duration > 0 } ?: Long.MAX_VALUE }
                    } else oldest
                    activeId = job.id
                    stopReason.set(null)
                    update(job.id) { it.copy(status = JobStatus.RUNNING, progress = null) }
                    saveHistory()
                    val result = run(job)
                    update(job.id) { result }
                    activeId = null
                    activeSession = null
                    saveHistory()
                }
            } finally {
                if (foregroundService) context.stopService(Intent(context, MediaProcessingService::class.java))
            }
        }
    }

    suspend fun clearCache(): Int = withContext(Dispatchers.IO) { files.clearTemporary { activeId } }

    private suspend fun run(job: MediaJob): MediaJob = withContext(Dispatchers.IO) {
        val output = files.temporary(job)
        val terminal = files.log(job.id)
        var stage = JobError.INPUT
        try {
            terminal.bufferedWriter().use { log ->
                val source = android.net.Uri.parse(job.source.uri)
                var input = files.input(source)
                val audioUri = job.externalAudio?.let { android.net.Uri.parse(it.uri) }
                var externalInput = audioUri?.let(files::input)
                stage = JobError.ENGINE
                val opus = if (job.format in listOf(OutputFormat.WEBM, OutputFormat.OPUS)) libOpus else "libopus"
                var hardware = MediaCommand.hardwareEligible(job)
                if (job.hardware && job.format.video && !hardware && job.format != OutputFormat.GIF) {
                    log.line("[engine] Software encoder selected. MediaCodec requires supported H.264/HEVC output with a target bitrate.")
                }
                var ok = execute(job, input, output, hardware, opus, externalInput, log)
                if (!ok && hardware && stopReason.get() == null) {
                    hardware = false
                    input = files.input(source)
                    externalInput = audioUri?.let(files::input)
                    log.line("[engine] MediaCodec failed. Retrying with software encoding.")
                    scope.launch { update(job.id) { it.copy(progress = null) } }
                    ok = execute(job, input, output, hardware, opus, externalInput, log)
                }
                stopReason.get()?.let { return@withContext stopped(job, it) }
                check(ok && output.length() > 0) { "FFmpeg did not create a valid output file" }
                stage = JobError.EXPORT
                val (uri, name) = files.publish(job, output) { stopReason.get() != null }
                log.line("[export] $name")
                job.copy(status = JobStatus.SUCCEEDED, progress = 100, output = uri, outputName = name)
            }
        } catch (error: Throwable) {
            if (error is CancellationException && stopReason.get() == null) throw error
            runCatching { terminal.appendText("\n[${stage.name.lowercase()}] ${error.message.orEmpty()}\n") }
            stopReason.get()?.let { stopped(job, it) } ?: job.copy(status = JobStatus.FAILED, error = stage)
        } finally {
            output.delete()
        }
    }

    private fun stopped(job: MediaJob, status: JobStatus) = job.copy(status = status,
        error = JobError.INTERRUPTED.takeIf { status == JobStatus.INTERRUPTED })

    private suspend fun execute(job: MediaJob, input: String, output: File, hardware: Boolean, opus: String, externalInput: String?, log: Writer): Boolean {
        if (stopReason.get() != null) return false
        val args = MediaCommand.arguments(job, input, output.absolutePath, hardware, opus, externalInput)
        log.line("$ ffmpeg " + args.joinToString(" ") { "'${it.replace("'", "'\\''")}'" })
        val writeLock = Any()
        val session = suspendCancellableCoroutine { continuation ->
            val running = FFmpegKit.executeWithArgumentsAsync(args, { completed ->
                continuation.resume(completed)
            }, { message ->
                synchronized(writeLock) { runCatching { log.write(message.message); log.flush() } }
            }, { statistics ->
                val progress = job.durationMs.takeIf { it > 0 }?.let { (statistics.time * 100 / it).toInt().coerceIn(0, 99) }
                if (progress != null) scope.launch {
                    update(job.id, persist = false) {
                        if (it.status == JobStatus.RUNNING && progress > (it.progress ?: -1)) it.copy(progress = progress) else it
                    }
                }
            })
            scope.launch {
                activeSession = running.sessionId
                if (stopReason.get() != null) FFmpegKit.cancel(running.sessionId)
            }
            continuation.invokeOnCancellation { FFmpegKit.cancel(running.sessionId) }
        }
        session.getAllLogs(3_000)
        synchronized(writeLock) { log.line("\n[ffmpeg] Exit code: ${session.returnCode ?: session.failStackTrace}") }
        return ReturnCode.isSuccess(session.returnCode)
    }

    private fun Writer.line(text: String) { write(text); write("\n"); flush() }

    private fun update(id: String, persist: Boolean = true, transform: (MediaJob) -> MediaJob) =
        mutate(persist) { jobs -> jobs.map { if (it.id == id) transform(it) else it } }

    private fun mutate(persist: Boolean = true, transform: (List<MediaJob>) -> List<MediaJob>) {
        _jobs.value = transform(_jobs.value)
        if (persist) scope.launch { saveHistory() }
    }

    private suspend fun saveHistory() = historyLock.withLock {
        val snapshot = _jobs.value
        withContext(Dispatchers.IO) {
            runCatching {
                val stream = history.startWrite()
                try {
                    stream.write(json.encodeToString(snapshot).encodeToByteArray())
                    history.finishWrite(stream)
                } catch (failure: Throwable) {
                    history.failWrite(stream)
                    throw failure
                }
            }.onFailure { android.util.Log.e("MediaRuntime", "Cannot persist task history", it) }
        }
    }
}
