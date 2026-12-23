package com.ytsaver.app.data.history

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.ytsaver.app.data.model.HistoryItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class HistoryRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val historyFile = File(context.filesDir, "download_history.json")

    private val _items = MutableStateFlow<List<HistoryItem>>(emptyList())
    val items: StateFlow<List<HistoryItem>> = _items.asStateFlow()

    init {
        scope.launch { loadFromDisk() }
    }

    private suspend fun loadFromDisk() = mutex.withLock {
        if (!historyFile.exists()) return@withLock
        val loaded = runCatching {
            json.decodeFromString<List<HistoryItem>>(historyFile.readText())
        }.getOrDefault(emptyList())
        _items.value = loaded.sortedByDescending { it.timestamp }
    }

    private fun saveToDiskLocked(list: List<HistoryItem>) {
        runCatching {
            historyFile.writeText(json.encodeToString(list))
        }
    }

    suspend fun addItem(item: HistoryItem) = mutex.withLock {
        val updated = (listOf(item) + _items.value).take(500)
        _items.value = updated
        withContext(Dispatchers.IO) { saveToDiskLocked(updated) }
    }

    suspend fun removeItem(item: HistoryItem, deleteFile: Boolean) = mutex.withLock {
        if (deleteFile) {
            withContext(Dispatchers.IO) {
                deleteUriSafely(item.fileUri)
            }
        }
        val updated = _items.value.filterNot { it.id == item.id }
        _items.value = updated
        withContext(Dispatchers.IO) { saveToDiskLocked(updated) }
    }

    private fun deleteUriSafely(uriStr: String) {
        val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return
        when (uri.scheme) {
            "file" -> uri.path?.let { File(it).delete() }
            "content" -> {
                val deletedByDoc = runCatching {
                    DocumentFile.fromSingleUri(context, uri)?.delete() == true
                }.getOrDefault(false)
                if (!deletedByDoc) {
                    runCatching { context.contentResolver.delete(uri, null, null) }
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                }
            }
        }
    }
}
