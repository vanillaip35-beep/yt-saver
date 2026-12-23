package com.ytsaver.app.engine

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.ytsaver.app.core.AppConfig
import com.ytsaver.app.core.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class SavedFileResult(
    val uriString: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
)

class StorageSaver(private val context: Context) {

    enum class TargetCollection {
        MOVIES,
        MUSIC,
        PICTURES,
        DOWNLOADS
    }

    suspend fun saveFile(
        sourceFile: File,
        desiredNameWithoutExt: String,
        collection: TargetCollection,
        safTreeUri: String?
    ): SavedFileResult = withContext(Dispatchers.IO) {
        val ext = sourceFile.extension.lowercase().ifBlank {
            when (collection) {
                TargetCollection.MOVIES -> "mp4"
                TargetCollection.MUSIC -> "mp3"
                TargetCollection.PICTURES -> "jpg"
                TargetCollection.DOWNLOADS -> "bin"
            }
        }
        val mime = mimeTypeForExt(ext, collection)
        val finalName = "${FormatUtils.sanitizeFileName(desiredNameWithoutExt)}.$ext"
        val size = sourceFile.length()

        if (!safTreeUri.isNullOrBlank()) {
            val safSaved = trySaveToSaf(sourceFile, finalName, mime, safTreeUri)
            if (safSaved != null) {
                return@withContext SavedFileResult(
                    uriString = safSaved.toString(),
                    fileName = finalName,
                    mimeType = mime,
                    sizeBytes = size
                )
            }
        }

        val mediaUri = saveToMediaStore(sourceFile, finalName, mime, collection)
        SavedFileResult(
            uriString = mediaUri.toString(),
            fileName = finalName,
            mimeType = mime,
            sizeBytes = size
        )
    }

    private fun trySaveToSaf(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        treeUriString: String
    ): Uri? = runCatching {
        val treeUri = Uri.parse(treeUriString)
        val dir = DocumentFile.fromTreeUri(context, treeUri) ?: return@runCatching null
        if (!dir.canWrite()) return@runCatching null
        val target = dir.createFile(mimeType, fileName) ?: return@runCatching null
        context.contentResolver.openOutputStream(target.uri)?.use { out ->
            sourceFile.inputStream().use { input ->
                input.copyTo(out)
            }
        } ?: return@runCatching null
        target.uri
    }.getOrNull()

    private fun saveToMediaStore(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        collection: TargetCollection
    ): Uri {
        val subFolder = FormatUtils.sanitizeFileName(AppConfig.APP_NAME, 32)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val (contentUri, relativeDir) = when (collection) {
                TargetCollection.MOVIES ->
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/$subFolder"
                TargetCollection.MUSIC ->
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/$subFolder"
                TargetCollection.PICTURES ->
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/$subFolder"
                TargetCollection.DOWNLOADS ->
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_DOWNLOADS}/$subFolder"
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val resolver = context.contentResolver
            val inserted = resolver.insert(contentUri, values)
                ?: throw IllegalStateException("MediaStore insert failed")

            try {
                resolver.openOutputStream(inserted)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("Cannot open MediaStore stream")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(inserted, values, null, null)
            } catch (e: Throwable) {
                runCatching { resolver.delete(inserted, null, null) }
                throw e
            }
            return inserted
        } else {
            val publicType = when (collection) {
                TargetCollection.MOVIES -> Environment.DIRECTORY_MOVIES
                TargetCollection.MUSIC -> Environment.DIRECTORY_MUSIC
                TargetCollection.PICTURES -> Environment.DIRECTORY_PICTURES
                TargetCollection.DOWNLOADS -> Environment.DIRECTORY_DOWNLOADS
            }
            val basePublic = Environment.getExternalStoragePublicDirectory(publicType)
            val targetDir = File(basePublic, subFolder).apply { mkdirs() }
            val destFile = resolveUniqueFile(targetDir, fileName)
            runCatching {
                sourceFile.copyTo(destFile, overwrite = true)
            }.getOrElse {
                val appFallbackDir = File(context.getExternalFilesDir(publicType), subFolder).apply { mkdirs() }
                val fallbackFile = resolveUniqueFile(appFallbackDir, fileName)
                sourceFile.copyTo(fallbackFile, overwrite = true)
                MediaScannerConnection.scanFile(context, arrayOf(fallbackFile.absolutePath), arrayOf(mimeType), null)
                return Uri.fromFile(fallbackFile)
            }
            MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(mimeType), null)
            return Uri.fromFile(destFile)
        }
    }

    private fun resolveUniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val name = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "")
        var idx = 1
        while (candidate.exists()) {
            val numbered = if (ext.isNotEmpty()) "${name}_$idx.$ext" else "${name}_$idx"
            candidate = File(dir, numbered)
            idx++
        }
        return candidate
    }

    private fun mimeTypeForExt(ext: String, collection: TargetCollection): String = when (ext) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "opus" -> "audio/opus"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "srt" -> "application/x-subrip"
        "vtt" -> "text/vtt"
        else -> when (collection) {
            TargetCollection.MOVIES -> "video/mp4"
            TargetCollection.MUSIC -> "audio/mpeg"
            TargetCollection.PICTURES -> "image/jpeg"
            TargetCollection.DOWNLOADS -> "application/octet-stream"
        }
    }
}
