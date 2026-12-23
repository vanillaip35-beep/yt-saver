package com.ytsaver.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.ytsaver.app.MainActivity
import com.ytsaver.app.R
import com.ytsaver.app.YtSaverApplication
import com.ytsaver.app.core.ErrorMapper
import com.ytsaver.app.core.FormatUtils
import com.ytsaver.app.data.model.DownloadStage
import com.ytsaver.app.data.model.DownloadStatus
import com.ytsaver.app.data.model.DownloadTask
import com.ytsaver.app.data.model.HistoryItem
import com.ytsaver.app.data.model.MediaOutputType
import com.ytsaver.app.engine.StorageSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val dispatchMutex = Mutex()
    private val pausedTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val canceledTaskIds = ConcurrentHashMap.newKeySet<String>()

    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastNotificationUpdateMs = 0L

    private val app: YtSaverApplication
        get() = application as YtSaverApplication

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
        registerWifiObserver()
        serviceScope.launch {
            app.queueRepository.loadInitial()
            scheduleNextDownloads()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForegroundStarted()
        when (intent?.action) {
            ACTION_START_SYNC -> {
                serviceScope.launch { scheduleNextDownloads() }
            }
            ACTION_CANCEL_ALL -> {
                serviceScope.launch { cancelAllActiveAndQueued() }
            }
            ACTION_PAUSE_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank()) {
                    serviceScope.launch { pauseTask(taskId) }
                }
            }
            ACTION_RESUME_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank()) {
                    serviceScope.launch {
                        app.queueRepository.updateTask(taskId) {
                            it.copy(status = DownloadStatus.QUEUED, errorMessage = null)
                        }
                        scheduleNextDownloads()
                    }
                }
            }
            ACTION_CANCEL_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank()) {
                    serviceScope.launch { cancelTask(taskId) }
                }
            }
            ACTION_RETRY_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank()) {
                    serviceScope.launch {
                        app.queueRepository.updateTask(taskId) {
                            it.copy(
                                status = DownloadStatus.QUEUED,
                                progressPercent = -1f,
                                stage = DownloadStage.PREPARING,
                                statusDetail = "",
                                speedText = "",
                                etaSeconds = -1L,
                                errorMessage = null
                            )
                        }
                        scheduleNextDownloads()
                    }
                }
            }
            else -> {
                serviceScope.launch { scheduleNextDownloads() }
            }
        }
        return START_STICKY
    }

    private fun ensureForegroundStarted() {
        val notif = buildProgressNotification(
            activeTasks = emptyList(),
            preparing = true
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                FOREGROUND_NOTIF_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(FOREGROUND_NOTIF_ID, notif)
        }
    }

    private fun registerWifiObserver() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        connectivityManager = cm
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                serviceScope.launch { scheduleNextDownloads() }
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    serviceScope.launch { scheduleNextDownloads() }
                }
            }
        }
        networkCallback = callback
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
        }
    }

    private fun isOnWifi(): Boolean {
        val cm = connectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private suspend fun scheduleNextDownloads() = dispatchMutex.withLock {
        val settings = app.userSettingsFlow.first()
        val tasks = app.queueRepository.tasks.value
        val wifiBlocked = settings.wifiOnly && !isOnWifi()

        if (wifiBlocked) {
            tasks.filter { it.status == DownloadStatus.QUEUED }.forEach { task ->
                app.queueRepository.updateTask(task.id) {
                    it.copy(status = DownloadStatus.WAITING_WIFI)
                }
            }
        } else {
            tasks.filter { it.status == DownloadStatus.WAITING_WIFI }.forEach { task ->
                app.queueRepository.updateTask(task.id) {
                    it.copy(status = DownloadStatus.QUEUED)
                }
            }
        }

        val currentTasks = app.queueRepository.tasks.value
        val runningCount = activeJobs.size
        val maxSlots = settings.maxConcurrentDownloads.coerceIn(1, 4)

        if (!wifiBlocked && runningCount < maxSlots) {
            val toLaunch = currentTasks
                .filter { it.status == DownloadStatus.QUEUED && !activeJobs.containsKey(it.id) }
                .take(maxSlots - runningCount)

            for (task in toLaunch) {
                val job = serviceScope.launch { runDownloadTask(task.id) }
                activeJobs[task.id] = job
            }
        }

        refreshForegroundOrStop()
    }

    private suspend fun runDownloadTask(taskId: String) {
        try {
            pausedTaskIds.remove(taskId)
            canceledTaskIds.remove(taskId)

            val task = app.queueRepository.tasks.value.firstOrNull { it.id == taskId } ?: return
            val settings = app.userSettingsFlow.first()

            app.queueRepository.updateTask(taskId) {
                it.copy(status = DownloadStatus.DOWNLOADING, errorMessage = null)
            }
            updateNotificationThrottled(force = true)

            if (!app.youtubeDlEngine.ensureInitialized()) {
                throw IllegalStateException(
                    app.youtubeDlEngine.state.value.initError ?: "Engine not ready"
                )
            }

            val jobRoot = File(cacheDir, "yt_jobs/$taskId")
            val outputDir = File(jobRoot, "out").apply { mkdirs() }
            val tempDir = File(jobRoot, "tmp").apply { mkdirs() }

            val baseName = FormatUtils.applyFilenameTemplate(
                template = settings.filenameTemplate,
                title = task.spec.title,
                uploader = task.spec.author,
                quality = task.spec.qualityLabel,
                id = task.spec.videoId
            )

            val outputFiles = app.youtubeDlEngine.executeDownload(
                taskId = taskId,
                spec = task.spec,
                outputDir = outputDir,
                tempDir = tempDir,
                baseFileName = baseName
            ) { progress, etaSec, speed, stage, detail ->
                val isProcessing = stage == DownloadStage.MERGING_FFMPEG ||
                    stage == DownloadStage.EXTRACTING_AUDIO ||
                    stage == DownloadStage.EMBEDDING_METADATA ||
                    stage == DownloadStage.CUTTING_FRAGMENT
                serviceScope.launch {
                    app.queueRepository.updateTask(taskId) { cur ->
                        if (cur.status == DownloadStatus.PAUSED || cur.status == DownloadStatus.CANCELED) {
                            cur
                        } else {
                            cur.copy(
                                status = if (isProcessing) DownloadStatus.PROCESSING else DownloadStatus.DOWNLOADING,
                                progressPercent = progress,
                                stage = stage,
                                statusDetail = detail,
                                etaSeconds = etaSec,
                                speedText = speed
                            )
                        }
                    }
                    updateNotificationThrottled(force = false)
                }
            }

            val primaryFile = outputFiles.firstOrNull { file ->
                val ext = file.extension.lowercase()
                ext != "srt" && ext != "vtt" && ext != "ass" && ext != "part" && ext != "ytdl"
            } ?: throw IllegalStateException("Output media file not produced")

            val targetCollection = if (task.spec.outputType == MediaOutputType.AUDIO_MP3 ||
                task.spec.outputType == MediaOutputType.AUDIO_M4A
            ) {
                StorageSaver.TargetCollection.MUSIC
            } else {
                StorageSaver.TargetCollection.MOVIES
            }

            val savedPrimary = app.storageSaver.saveFile(
                sourceFile = primaryFile,
                desiredNameWithoutExt = baseName,
                collection = targetCollection,
                safTreeUri = settings.safTreeUri
            )

            // Save separate subtitle files if requested (not embedded)
            if (!task.spec.embedSubtitles) {
                outputFiles.filter {
                    val ext = it.extension.lowercase()
                    ext == "srt" || ext == "vtt"
                }.forEach { subFile ->
                    runCatching {
                        app.storageSaver.saveFile(
                            sourceFile = subFile,
                            desiredNameWithoutExt = "${baseName}_${task.spec.subtitleLang.orEmpty()}",
                            collection = StorageSaver.TargetCollection.DOWNLOADS,
                            safTreeUri = settings.safTreeUri
                        )
                    }
                }
            }

            // Clean up temporary files only after successful save
            runCatching { jobRoot.deleteRecursively() }

            val fragmentRange = if (task.spec.isFragment && task.spec.fragmentEndSec > task.spec.fragmentStartSec) {
                "${FormatUtils.formatFullHms(task.spec.fragmentStartSec)} - ${FormatUtils.formatFullHms(task.spec.fragmentEndSec)}"
            } else {
                null
            }

            app.historyRepository.addItem(
                HistoryItem(
                    title = task.spec.title,
                    author = task.spec.author,
                    platform = task.spec.platform,
                    outputType = task.spec.outputType,
                    qualityLabel = task.spec.qualityLabel,
                    fileUri = savedPrimary.uriString,
                    fileName = savedPrimary.fileName,
                    mimeType = savedPrimary.mimeType,
                    thumbnailUrl = task.spec.thumbnailUrl,
                    fileSizeBytes = savedPrimary.sizeBytes,
                    durationSeconds = if (task.spec.isFragment) {
                        (task.spec.fragmentEndSec - task.spec.fragmentStartSec).coerceAtLeast(0L)
                    } else {
                        task.spec.durationSeconds
                    },
                    isFragment = task.spec.isFragment,
                    fragmentRange = fragmentRange
                )
            )

            app.queueRepository.updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.COMPLETED,
                    progressPercent = 100f,
                    speedText = "",
                    etaSeconds = 0L
                )
            }
            postCompletionNotification(task.spec.title, success = true, errorText = null)
        } catch (ce: CancellationException) {
            handleInterruptState(taskId)
        } catch (e: YoutubeDL.CanceledException) {
            handleInterruptState(taskId)
        } catch (e: Throwable) {
            if (pausedTaskIds.contains(taskId) || canceledTaskIds.contains(taskId)) {
                handleInterruptState(taskId)
            } else {
                val friendly = ErrorMapper.map(this, e)
                app.queueRepository.updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedText = "",
                        errorMessage = friendly.userMessage
                    )
                }
                val title = app.queueRepository.tasks.value.firstOrNull { it.id == taskId }?.spec?.title
                    ?: getString(R.string.app_name)
                postCompletionNotification(title, success = false, errorText = friendly.userMessage)
            }
        } finally {
            activeJobs.remove(taskId)
            pausedTaskIds.remove(taskId)
            canceledTaskIds.remove(taskId)
            scheduleNextDownloads()
        }
    }

    private suspend fun handleInterruptState(taskId: String) {
        when {
            pausedTaskIds.contains(taskId) -> {
                app.queueRepository.updateTask(taskId) {
                    it.copy(status = DownloadStatus.PAUSED, speedText = "", etaSeconds = -1L)
                }
            }
            canceledTaskIds.contains(taskId) -> {
                runCatching { File(cacheDir, "yt_jobs/$taskId").deleteRecursively() }
                app.queueRepository.updateTask(taskId) {
                    it.copy(status = DownloadStatus.CANCELED, speedText = "", etaSeconds = -1L)
                }
            }
        }
    }

    private suspend fun pauseTask(taskId: String) {
        pausedTaskIds.add(taskId)
        app.youtubeDlEngine.cancelProcess(taskId)
        activeJobs[taskId]?.cancel()
        app.queueRepository.updateTask(taskId) {
            if (it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.WAITING_WIFI ||
                it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.PROCESSING
            ) {
                it.copy(status = DownloadStatus.PAUSED, speedText = "", etaSeconds = -1L)
            } else {
                it
            }
        }
        refreshForegroundOrStop()
    }

    private suspend fun cancelTask(taskId: String) {
        canceledTaskIds.add(taskId)
        app.youtubeDlEngine.cancelProcess(taskId)
        activeJobs[taskId]?.cancel()
        runCatching { File(cacheDir, "yt_jobs/$taskId").deleteRecursively() }
        app.queueRepository.updateTask(taskId) {
            it.copy(status = DownloadStatus.CANCELED, speedText = "", etaSeconds = -1L)
        }
        refreshForegroundOrStop()
    }

    private suspend fun cancelAllActiveAndQueued() {
        val all = app.queueRepository.tasks.value
        all.filter {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.PROCESSING ||
                it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.WAITING_WIFI
        }.forEach { task ->
            canceledTaskIds.add(task.id)
            app.youtubeDlEngine.cancelProcess(task.id)
            activeJobs[task.id]?.cancel()
            runCatching { File(cacheDir, "yt_jobs/${task.id}").deleteRecursively() }
            app.queueRepository.updateTask(task.id) {
                it.copy(status = DownloadStatus.CANCELED, speedText = "", etaSeconds = -1L)
            }
        }
        refreshForegroundOrStop()
    }

    private fun refreshForegroundOrStop() {
        val tasks = app.queueRepository.tasks.value
        val active = tasks.filter {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.PROCESSING
        }
        val queued = tasks.any { it.status == DownloadStatus.QUEUED }
        if (active.isEmpty() && !queued && activeJobs.isEmpty()) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else {
            updateNotificationThrottled(force = true)
        }
    }

    private fun updateNotificationThrottled(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotificationUpdateMs < 500L) return
        lastNotificationUpdateMs = now
        val active = app.queueRepository.tasks.value.filter {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.PROCESSING
        }
        val notif = buildProgressNotification(activeTasks = active, preparing = active.isEmpty())
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(FOREGROUND_NOTIF_ID, notif)
    }

    private fun buildProgressNotification(
        activeTasks: List<DownloadTask>,
        preparing: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, DownloadForegroundService::class.java).apply {
                action = ACTION_CANCEL_ALL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val primary = activeTasks.firstOrNull()
        val title = if (activeTasks.isEmpty()) {
            getString(R.string.app_name)
        } else {
            getString(R.string.notif_downloading_title, activeTasks.size)
        }

        val indeterminate = preparing ||
            primary == null ||
            primary.status == DownloadStatus.PROCESSING ||
            primary.progressPercent < 0f

        val stageText = when (primary?.stage) {
            DownloadStage.PREPARING -> getString(R.string.stage_preparing)
            DownloadStage.FETCHING_INFO -> getString(R.string.stage_fetching_info)
            DownloadStage.CUTTING_FRAGMENT -> getString(R.string.stage_cutting_fragment)
            DownloadStage.MERGING_FFMPEG -> getString(R.string.status_processing)
            DownloadStage.EXTRACTING_AUDIO -> getString(R.string.stage_extracting_audio)
            DownloadStage.EMBEDDING_METADATA -> getString(R.string.stage_embedding_metadata)
            DownloadStage.DOWNLOADING, null -> getString(R.string.status_downloading)
        }

        val contentText = when {
            preparing || primary == null -> getString(R.string.notif_preparing)
            indeterminate -> {
                val detailPart = if (primary.statusDetail.isNotBlank()) " • ${primary.statusDetail}" else ""
                val speedPart = if (primary.speedText.isNotBlank()) " • ${primary.speedText}" else ""
                "${primary.spec.title} • $stageText$detailPart$speedPart"
            }
            else -> {
                val pct = primary.progressPercent.toInt()
                val speedPart = if (primary.speedText.isNotBlank()) " • ${primary.speedText}" else ""
                val etaPart = if (primary.etaSeconds > 0) {
                    " • ${FormatUtils.formatDuration(primary.etaSeconds)}"
                } else ""
                "${primary.spec.title} ($pct%$speedPart$etaPart)"
            }
        }

        val knownProgress = activeTasks.map { it.progressPercent }.filter { it >= 0f }
        val avgProgress = if (knownProgress.isNotEmpty()) {
            knownProgress.average().toInt().coerceIn(0, 100)
        } else 0

        return NotificationCompat.Builder(this, CHANNEL_PROGRESS_ID)
            .setSmallIcon(R.drawable.ic_notification_download)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setContentIntent(openIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, if (indeterminate) 0 else avgProgress, indeterminate)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.cancel),
                cancelIntent
            )
            .build()
    }

    private fun postCompletionNotification(title: String, success: Boolean, errorText: String?) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = PendingIntent.getActivity(
            this,
            20,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ALERTS_ID)
            .setSmallIcon(R.drawable.ic_notification_download)
            .setContentTitle(
                if (success) getString(R.string.notif_completed_title)
                else getString(R.string.notif_failed_title)
            )
            .setContentText(if (success) title else "$title — ${errorText.orEmpty()}")
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        nm.notify((System.currentTimeMillis() and 0x7FFFFFFF).toInt(), notif)
    }

    override fun onDestroy() {
        networkCallback?.let { cb ->
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_PROGRESS_ID = "ytsaver_downloads_progress"
        const val CHANNEL_ALERTS_ID = "ytsaver_downloads_alerts"
        const val FOREGROUND_NOTIF_ID = 1001

        const val ACTION_START_SYNC = "com.ytsaver.app.ACTION_START_SYNC"
        const val ACTION_CANCEL_ALL = "com.ytsaver.app.ACTION_CANCEL_ALL"
        const val ACTION_PAUSE_TASK = "com.ytsaver.app.ACTION_PAUSE_TASK"
        const val ACTION_RESUME_TASK = "com.ytsaver.app.ACTION_RESUME_TASK"
        const val ACTION_CANCEL_TASK = "com.ytsaver.app.ACTION_CANCEL_TASK"
        const val ACTION_RETRY_TASK = "com.ytsaver.app.ACTION_RETRY_TASK"
        const val EXTRA_TASK_ID = "extra_task_id"

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val progressChannel = NotificationChannel(
                    CHANNEL_PROGRESS_ID,
                    context.getString(R.string.notif_channel_downloads),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notif_channel_downloads_desc)
                    setShowBadge(false)
                }
                val alertsChannel = NotificationChannel(
                    CHANNEL_ALERTS_ID,
                    context.getString(R.string.notif_completed_title),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                nm.createNotificationChannel(progressChannel)
                nm.createNotificationChannel(alertsChannel)
            }
        }

        fun sendAction(context: Context, action: String, taskId: String? = null) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                this.action = action
                if (taskId != null) putExtra(EXTRA_TASK_ID, taskId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
