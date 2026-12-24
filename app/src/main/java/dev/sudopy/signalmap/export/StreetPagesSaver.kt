package dev.sudopy.signalmap.export

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.offline.MapRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File

/** Writes every page and one combined image into the chosen folder. Nothing is left behind when it fails. */
internal suspend fun saveStreetPages(
    context: Context,
    folder: Uri,
    pages: List<StreetMapPage>,
    archives: Map<MapRegion, File>,
    layer: MapLayer,
    onPageSaved: () -> Unit,
) {
    val resolver = context.contentResolver
    val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
    val created = mutableListOf<Uri>()
    fun createPng(name: String): Uri = requireNotNull(DocumentsContract.createDocument(resolver, parent, "image/png", name)).also(created::add)
    try {
        withContext(Dispatchers.IO) {
            val combined = createPng(STREET_MAP_STACK_FILENAME)
            requireNotNull(resolver.openOutputStream(combined)).buffered().use { output ->
                StreetMapStackPng(output, pages.map { it.imageSize() }).use { stack ->
                    for ((index, item) in pages.withIndex()) {
                        val bitmap = withContext(Dispatchers.Main) { renderStreetPage(context, item, item.region?.let(archives::get), layer).map }
                        try {
                            val file = createPng(streetMapPageFilename(index + 1, pages.size))
                            requireNotNull(resolver.openOutputStream(file)).buffered().use {
                                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                            }
                            stack.append(bitmap)
                        } finally {
                            bitmap.recycle()
                        }
                        withContext(Dispatchers.Main) { onPageSaved() }
                    }
                    stack.finish()
                }
            }
        }
    } catch (error: Exception) {
        // Delete only outputs newly created by this attempt, never existing files in the chosen folder.
        withContext(NonCancellable + Dispatchers.IO) {
            created.forEach { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
        }
        throw error
    }
}
