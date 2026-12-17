package dev.sudopy.signalmap

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream
import java.util.concurrent.TimeUnit

internal enum class ShareFormat(val mime: String, val filename: String) {
    CSV("text/csv", "SignalMap-checks.csv"),
    PNG("image/png", "SignalMap-survey.png"),
    HTML("text/html", "SignalMap-survey.html"),
}

internal fun Context.shareCsv(store: CheckStore, projectId: Long): Intent = prepareShare(ShareFormat.CSV) { stream ->
    stream.bufferedWriter().use { store.writeCsv(it, projectId) }
}

internal fun Context.sharePng(image: Bitmap, filename: String = ShareFormat.PNG.filename): Intent = prepareShare(ShareFormat.PNG, filename) { stream ->
    check(image.compress(Bitmap.CompressFormat.PNG, 100, stream))
}

internal fun Context.shareHtml(bytes: ByteArray): Intent = prepareShare(ShareFormat.HTML) { it.write(bytes) }

// Give the chosen recipient access to a single immutable copy. Never reuse an earlier URI.
private fun Context.prepareShare(format: ShareFormat, filename: String = format.filename, write: (OutputStream) -> Unit): Intent {
    val directory = cacheDir.resolve("shared-exports")
    check(directory.isDirectory || directory.mkdirs())
    val expiry = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(24)
    directory.listFiles()?.filter { it.lastModified() < expiry }?.forEach { it.delete() }
    val file = File.createTempFile("survey-", "." + format.filename.substringAfterLast('.'), directory)
    try {
        file.outputStream().buffered().use(write)
        val uri = FileProvider.getUriForFile(this, "$packageName.exports", file, filename)
        return Intent(Intent.ACTION_SEND).apply {
            type = format.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(contentResolver, filename, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    } catch (error: Exception) {
        file.delete()
        throw error
    }
}
