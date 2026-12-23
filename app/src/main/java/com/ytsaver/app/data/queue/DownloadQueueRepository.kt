package com.ytsaver.app.data.queue

import android.content.Context
import com.ytsaver.app.data.model.DownloadStatus
import com.ytsaver.app.data.model.DownloadTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class DownloadQueueRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private val queueFile = File(context.filesDir, "download_queue.json")

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    suspend fun loadInitial() = mutex.withLock {
        val loaded = withContext(Dispatchers.IO) {
            if (!queueFile.exists()) return@withContext emptyList()
            runCatching {
                json.decodeFromString<List<DownloadTask>>(queueFile.readText())
            }.getOrDefault(emptyList())
        }
        // Any in-flight tasks interrupted by process kill become paused so user/queue can resume cleanly
        val normalized = loaded.map { task ->
            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PROCESSING) {
                task.copy(status = DownloadStatus.PAUSED, speedText = "", etaSeconds = -1L)
            } else {
                task
            }
        }
        _tasks.value = normalized
        withContext(Dispatchers.IO) { saveLocked(normalized) }
    }

    private fun saveLocked(list: List<DownloadTask>) {
        runCatching {
            queueFile.writeText(json.encodeToString(list))
        }
    }

    suspend fun enqueue(newTasks: List<DownloadTask>) = mutex.withLock {
        val updated = _tasks.value + newTasks
        _tasks.value = updated
        withContext(Dispatchers.IO) { saveLocked(updated) }
    }

    suspend fun updateTask(taskId: String, transform: (DownloadTask) -> DownloadTask) = mutex.withLock {
        var changed = false
        val updated = _tasks.value.map { task ->
            if (task.id == taskId) {
                changed = true
                transform(task)
            } else {
                task
            }
        }
        if (changed) {
            _tasks.value = updated
            withContext(Dispatchers.IO) { saveLocked(updated) }
        }
    }

    suspend fun removeTask(taskId: String) = mutex.withLock {
        val updated = _tasks.value.filterNot { it.id == taskId }
        _tasks.value = updated
        withContext(Dispatchers.IO) { saveLocked(updated) }
    }

    suspend fun clearFinished() = mutex.withLock {
        val updated = _tasks.value.filterNot {
            it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.CANCELED
        }
        _tasks.value = updated
        withContext(Dispatchers.IO) { saveLocked(updated) }
    }
}
