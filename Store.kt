package com.jakob.cover

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

object Store {
    private fun insert(ctx: Context, bytes: ByteArray, name: String, mime: String, toDownloads: Boolean) {
        val v = ContentValues()
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        v.put(MediaStore.MediaColumns.MIME_TYPE, mime)
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, (if (toDownloads) Environment.DIRECTORY_DOWNLOADS else Environment.DIRECTORY_PICTURES) + "/Vynl")
        v.put(MediaStore.MediaColumns.IS_PENDING, 1)
        val r = ctx.contentResolver
        val collection: Uri = if (toDownloads) MediaStore.Downloads.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = r.insert(collection, v) ?: throw Exception("insert failed")
        try {
            val os = r.openOutputStream(uri) ?: throw Exception("could not open output stream")
            os.use { it.write(bytes) }
            val done = ContentValues()
            done.put(MediaStore.MediaColumns.IS_PENDING, 0)
            r.update(uri, done, null, null)
        } catch (e: Throwable) {
            try { r.delete(uri, null, null) } catch (_: Throwable) { }
            throw e
        }
    }

    /** Saves to the gallery (Pictures/Vynl); falls back to Downloads/Vynl. Returns a message for the user. */
    fun saveToGallery(ctx: Context, bytes: ByteArray, name: String, mime: String): String {
        val errs = ArrayList<String>()
        for (dl in listOf(false, true)) {
            try {
                insert(ctx, bytes, name, mime, dl)
                val where = if (dl) "Downloads/Vynl" else "Pictures/Vynl (gallery)"
                return "Saved " + (bytes.size / 1024) + " KB · " + where + " · " + name +
                    (if (errs.isEmpty()) "" else " (gallery failed: " + errs[0] + ")")
            } catch (e: Throwable) {
                errs.add(e.javaClass.simpleName + ": " + e.message)
            }
        }
        throw Exception(errs.joinToString(" | "))
    }

    /** Opens the Android share sheet with the file. */
    fun share(ctx: Context, bytes: ByteArray, name: String, mime: String) {
        val dir = File(ctx.cacheDir, "share")
        dir.mkdirs()
        val f = File(dir, name)
        f.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
        val i = Intent(Intent.ACTION_SEND)
        i.type = mime
        i.putExtra(Intent.EXTRA_STREAM, uri)
        i.clipData = ClipData.newRawUri("", uri)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, null))
    }
}
