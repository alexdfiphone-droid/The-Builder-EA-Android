package com.tbea.builder

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

class FileDownloadHelper(private val context: Context) {
    fun saveBase64File(base64Data: String, fileName: String, mimeType: String): Uri? {
        val bytes = android.util.Base64.decode(base64Data, android.util.Base64.NO_WRAP)
        val targetFileName = sanitizeFileName(fileName)
        val targetUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToMediaStore(targetFileName, mimeType, bytes)
        } else {
            saveToLegacyStorage(targetFileName, mimeType, bytes)
        }
        targetUri?.let {
            Toast.makeText(
                context,
                context.getString(R.string.download_saved, targetFileName, getDisplayPath(it)),
                Toast.LENGTH_LONG
            ).show()
        }
        return targetUri
    }

    fun shareBase64File(base64Data: String, fileName: String, mimeType: String) {
        val bytes = android.util.Base64.decode(base64Data, android.util.Base64.NO_WRAP)
        val targetFileName = sanitizeFileName(fileName)
        val tempFile = File(context.cacheDir, targetFileName)
        tempFile.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, targetFileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Condividi file")
        if (context is Activity) {
            context.startActivity(chooser)
        } else {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }
    }

    private fun sanitizeFileName(fileName: String): String {
        val name = fileName.substringBeforeLast('.')
        val extension = fileName.substringAfterLast('.', "")
        val safeName = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val safeExtension = extension.replace(Regex("[^a-zA-Z0-9._-]"), "").lowercase(Locale.US)
        return if (safeExtension.isNotEmpty()) "$safeName.$safeExtension" else safeName
    }

    private fun saveToMediaStore(fileName: String, mimeType: String, bytes: ByteArray): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/TheBuilderEA")
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Files.getContentUri("external"), values) ?: return null
        resolver.openOutputStream(uri)?.use { it.write(bytes) }
        return uri
    }

    private fun saveToLegacyStorage(fileName: String, mimeType: String, bytes: ByteArray): Uri? {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val targetDir = File(downloadsDir, "TheBuilderEA")
        if (!targetDir.exists()) targetDir.mkdirs()
        val targetFile = File(targetDir, fileName)
        FileOutputStream(targetFile).use { it.write(bytes) }
        return Uri.fromFile(targetFile)
    }

    private fun getDisplayPath(uri: Uri): String {
        return when {
            uri.scheme == "content" -> "Downloads/TheBuilderEA"
            else -> uri.path.orEmpty()
        }
    }
}
