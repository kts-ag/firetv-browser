package com.firetv.browser.adblock

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Fire TV / Android 7-14 compatible helper for exporting and importing
 * filter backup JSON files via public Downloads (surviving reinstalls)
 * with graceful app-external fallback and optional SAF URI reading.
 */
object FilterBackupFileHelper {

    const val BACKUP_FILE_NAME = "firetv_browser_filters.json"

    fun needsLegacyStoragePermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) return false
        val writeGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        val readGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        return !writeGranted || !readGranted
    }

    fun exportToFile(context: Context, jsonContent: String): Result<String> {
        val bytes = jsonContent.toByteArray(StandardCharsets.UTF_8)

        // Always keep an app-external mirror copy as fallback
        runCatching {
            val fallback = getAppFallbackFile(context)
            fallback.parentFile?.mkdirs()
            fallback.writeBytes(bytes)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mediaRes = runCatching { writeToMediaStoreDownloads(context, bytes) }
            if (mediaRes.isSuccess) {
                return Result.success("Download/$BACKUP_FILE_NAME")
            }
        } else {
            val publicRes = runCatching {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dir.mkdirs()
                val file = File(dir, BACKUP_FILE_NAME)
                file.writeBytes(bytes)
                file.absolutePath
            }
            if (publicRes.isSuccess) {
                return Result.success("Download/$BACKUP_FILE_NAME")
            }
        }

        // Fallback to app-specific external Downloads directory (never requires permission)
        return runCatching {
            val fallback = getAppFallbackFile(context)
            fallback.parentFile?.mkdirs()
            fallback.writeBytes(bytes)
            fallback.absolutePath
        }
    }

    fun importFromDefaultFile(context: Context): Result<Pair<String, String>> {
        // 1. Try direct public Download file (Fire OS 6/7 or devices with direct access)
        val publicFile = runCatching {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val file = File(dir, BACKUP_FILE_NAME)
            if (file.exists() && file.canRead()) {
                Pair("Download/$BACKUP_FILE_NAME", file.readText(StandardCharsets.UTF_8))
            } else {
                null
            }
        }.getOrNull()
        if (publicFile != null) {
            return Result.success(publicFile)
        }

        // 2. On Android 10+ (API 29+), query MediaStore.Downloads
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mediaText = runCatching { readFromMediaStoreDownloads(context) }.getOrNull()
            if (mediaText != null) {
                return Result.success(Pair("Download/$BACKUP_FILE_NAME", mediaText))
            }
        }

        // 3. Fallback to app-specific external backup file
        val fallback = getAppFallbackFile(context)
        if (fallback.exists() && fallback.canRead()) {
            return runCatching {
                Pair(fallback.absolutePath, fallback.readText(StandardCharsets.UTF_8))
            }
        }

        return Result.failure(
            IllegalStateException("백업 파일(Download/$BACKUP_FILE_NAME)을 찾지 못했습니다. 먼저 [파일로 내보내기]를 실행하거나 JSON 텍스트를 붙여넣어 주세요.")
        )
    }

    fun readFromUri(context: Context, uri: Uri): Result<String> {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().toString(StandardCharsets.UTF_8)
            } ?: throw IllegalStateException("선택한 파일을 열 수 없습니다.")
        }
    }

    private fun getAppFallbackFile(context: Context): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        return File(base, BACKUP_FILE_NAME)
    }

    private fun writeToMediaStoreDownloads(context: Context, bytes: ByteArray) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI

        // Remove previous backup entry owned by this app to avoid (1), (2) duplicates
        resolver.delete(
            collection,
            "${MediaStore.Downloads.DISPLAY_NAME} = ?",
            arrayOf(BACKUP_FILE_NAME)
        )

        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, BACKUP_FILE_NAME)
            put(MediaStore.Downloads.MIME_TYPE, "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("MediaStore Downloads에 파일을 생성할 수 없습니다.")
        resolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
            out.flush()
        } ?: throw IllegalStateException("백업 파일 스트림을 열 수 없습니다.")
    }

    private fun readFromMediaStoreDownloads(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Downloads._ID)
        resolver.query(
            collection,
            projection,
            "${MediaStore.Downloads.DISPLAY_NAME} = ?",
            arrayOf(BACKUP_FILE_NAME),
            "${MediaStore.Downloads.DATE_MODIFIED} DESC"
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                val uri = ContentUris.withAppendedId(collection, id)
                return resolver.openInputStream(uri)?.use { stream ->
                    stream.readBytes().toString(StandardCharsets.UTF_8)
                }
            }
        }
        return null
    }
}
