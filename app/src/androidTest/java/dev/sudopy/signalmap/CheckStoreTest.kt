package dev.sudopy.signalmap

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CheckStoreTest {
    @Test fun pagesRemainStableAcrossInsertsAndExportsIncludeOlderRows() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "checks-test-${UUID.randomUUID()}.db"
        try {
            CheckStore(context, name).use { store ->
                val fix = GpsFix(32.1, 34.7, 8f, 0)
                val original = Check(0, 10, Result.GOOD, 100, fix, -105, true)
                val oldest = store.save(original)
                val unpinned = store.save(original.copy(fix = null))
                val newest = store.save(original.copy(surveyId = 20))
                val firstPage = store.history(null, 2)

                val inserted = store.save(original.copy(surveyId = 20, result = Result.WEAK))
                assertEquals(original.copy(id = oldest.id), oldest)
                assertEquals(listOf(newest, unpinned), firstPage)
                assertEquals(listOf(oldest), store.history(firstPage.last().id, 2))
                assertEquals(listOf(inserted, newest), store.latestPins(2))
                assertEquals(1, store.unpinnedCount())
                assertEquals(2, store.surveyCount(20))

                val csv = StringBuilder().also(store::writeCsv).lines()
                assertEquals(listOf("10", "10", "20", "20"), csv.drop(1).filter(String::isNotEmpty).map { it.substringBefore(',') })
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
