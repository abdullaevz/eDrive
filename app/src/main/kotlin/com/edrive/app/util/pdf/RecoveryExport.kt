package com.edrive.app.util.pdf

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.edrive.app.data.RecoveryFile
import com.edrive.crypto.VaultHeader
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Açar sənədi (PDF) və bərpa faylı (JSON) birlikdə saxlanılır:
 *  - Android 10+: `Download/eDrive-berpa/` qovluğuna birbaşa (icazə və seçici olmadan, `MediaStore`);
 *  - istifadəçinin seçdiyi qovluğa (sistem qovluq seçicisi, `OpenDocumentTree`) — Android 8–9-da yeganə yol.
 * Hər iki fayl açarı açıq mətnlə saxlayır: onları təhlükəsiz saxlamaq istifadəçinin məsuliyyətidir.
 */
object RecoveryExport {
    const val FOLDER = "eDrive-berpa"

    /** Downloads-a birbaşa yazmaq mümkündürmü (Android 10+). */
    val downloadsAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun fileNames(now: Date = Date()): Pair<String, String> {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(now)
        return "eDrive-tehlukesizlik-acari-$stamp.pdf" to "eDrive-berpa-$stamp.json"
    }

    /**
     * @param treeUri seçilmiş qovluq; `null` — `Download/eDrive-berpa/`
     * @return istifadəçiyə göstəriləcək yer
     * @throws IOException fayl yaradılmadısa və ya yazılmadısa
     */
    fun save(context: Context, treeUri: Uri?, email: String, key: CharArray, header: VaultHeader): String {
        val (pdfName, jsonName) = fileNames()
        val json = RecoveryFile(securityKey = String(key), vault = header).toJson().toByteArray(Charsets.UTF_8)
        val writePdf: (OutputStream) -> Unit = { RecoveryDocuments.writeSecurityKey(it, email, key, header) }
        val writeJson: (OutputStream) -> Unit = { it.write(json) }
        return if (treeUri == null) {
            check(downloadsAvailable) { "Bu Android versiyasında qovluq seçilməlidir" }
            insertDownload(context, pdfName, "application/pdf", writePdf)
            insertDownload(context, jsonName, "application/json", writeJson)
            "Download/$FOLDER"
        } else {
            val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
            createInTree(context, parent, pdfName, "application/pdf", writePdf)
            createInTree(context, parent, jsonName, "application/json", writeJson)
            treeUri.lastPathSegment?.substringAfter(':')?.ifBlank { null } ?: "seçilmiş qovluq"
        }
    }

    private fun insertDownload(context: Context, name: String, mime: String, write: (OutputStream) -> Unit) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("Fayl yaradılmadı")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("Fayl açılmadı")).use(write)
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    private fun createInTree(context: Context, parent: Uri, name: String, mime: String, write: (OutputStream) -> Unit) {
        val resolver = context.contentResolver
        val doc = DocumentsContract.createDocument(resolver, parent, mime, name) ?: throw IOException("Fayl yaradılmadı")
        try {
            (resolver.openOutputStream(doc) ?: throw IOException("Fayl açılmadı")).use(write)
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, doc) }
            throw e
        }
    }
}
