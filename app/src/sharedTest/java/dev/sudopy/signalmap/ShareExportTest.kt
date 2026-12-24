package dev.sudopy.signalmap

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.export.ImageLayers
import dev.sudopy.signalmap.export.renderSurveyExport
import dev.sudopy.signalmap.export.shareCsv
import dev.sudopy.signalmap.export.sharePng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ShareExportTest {
    @Test fun sharesOnlyTheSelectedProjectAndRenderedImageWithReadAccess() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val name = "sharing-${UUID.randomUUID()}.db"
        val files = mutableListOf<Uri>()
        fun attachment(send: Intent, mime: String): Uri {
            val uri = requireNotNull(IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
            files.add(uri)
            assertEquals(Intent.ACTION_SEND, send.action)
            assertEquals(mime, send.type)
            assertEquals("content", uri.scheme)
            assertEquals("${context.packageName}.exports", uri.authority)
            assertEquals(uri, send.clipData?.getItemAt(0)?.uri)
            assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, send.flags)
            val chooser = Intent.createChooser(send, null)
            assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, chooser.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
            return uri
        }
        try {
            CheckStore(context, name).use { store ->
                val project = store.createProject("Test")
                store.save(Check(0, 1, Result.WEAK, 1, null))
                val check = store.save(Check(0, 2, Result.GOOD, 2, mapPoint(32.79, 35.47)), project.id)
                val csv = attachment(context.shareCsv(store, project.id), "text/csv")
                val contents = requireNotNull(resolver.openInputStream(csv)).bufferedReader().use { it.readText() }
                assertTrue("GOOD" in contents)
                assertFalse("WEAK" in contents)
                val bitmap = renderSurveyExport(context, listOf(check), ImageLayers()).map
                val png = attachment(context.sharePng(bitmap), "image/png")
                assertNotEquals(csv, png)
                val decoded = requireNotNull(resolver.openInputStream(png)).use { BitmapFactory.decodeStream(it) }
                assertTrue(bitmap.sameAs(decoded))
            }
        } finally {
            files.forEach { resolver.delete(it, null, null) }
            context.deleteDatabase(name)
        }
    }
}
