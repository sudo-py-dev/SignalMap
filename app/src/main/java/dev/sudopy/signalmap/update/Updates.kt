package dev.sudopy.signalmap.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import dev.sudopy.signalmap.BuildConfig
import dev.sudopy.signalmap.R
import org.json.JSONException
import java.io.IOException

private const val DAY_MS = 24 * 60 * 60 * 1000L
private const val GOOGLE_PLAY = "com.android.vending"

internal enum class UpdateAnswer(val label: Int) {
    CHECKING(R.string.update_checking),
    NEWEST(R.string.update_newest),
    NONE(R.string.update_no_answer),
}

/** Asks GitHub for a newer version. It only tells the person: the browser downloads, and Android asks before it installs. */
internal class Updates(
    context: Context,
    private val installed: String = BuildConfig.VERSION_NAME,
    /** Google Play updates its own copies, and a link to another copy has no place there. */
    val supported: Boolean = !context.isFromGooglePlay(),
    private val now: () -> Long = System::currentTimeMillis,
    private val load: suspend () -> AppUpdate? = ::loadNewestVersion,
) {
    private val file = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private var hidden by mutableStateOf(file.getString("hidden", null))

    var daily by mutableStateOf(file.getBoolean("daily", true))
        private set
    var answer by mutableStateOf<UpdateAnswer?>(null)
        private set

    /** Kept on the phone, so it is still known without internet. Gone once that version is installed. */
    var newer by mutableStateOf(savedUpdate())
        private set

    /** What the map screen offers: nothing when the person said "Later" or turned it off. */
    val offer: AppUpdate? get() = newer?.takeIf { supported && daily && it.version != hidden }

    fun tellMe(on: Boolean) {
        daily = on
        file.edit { putBoolean("daily", on) }
    }

    /** Hides this version. The next one is offered again. */
    fun later() {
        hidden = newer?.version
        file.edit { putString("hidden", hidden) }
    }

    /** At most once a day, and silent when there is no answer. */
    suspend fun checkDaily() {
        if (!supported || !daily || now() - file.getLong("checked", 0L) in 0 until DAY_MS) return
        check()
        answer = null
    }

    suspend fun check() {
        if (answer == UpdateAnswer.CHECKING) return
        answer = UpdateAnswer.CHECKING
        var result: UpdateAnswer? = null
        try {
            newer = load()?.takeIf { isNewer(it.version, installed) }
            file.edit {
                putLong("checked", now())
                putString("version", newer?.version)
                putString("link", newer?.link)
            }
            if (newer == null) result = UpdateAnswer.NEWEST
        } catch (_: IOException) {
            result = UpdateAnswer.NONE
        } catch (_: JSONException) {
            result = UpdateAnswer.NONE
        } finally {
            answer = result
        }
    }

    private fun savedUpdate(): AppUpdate? {
        val version = file.getString("version", null) ?: return null
        val link = file.getString("link", null) ?: return null
        return AppUpdate(version, link).takeIf { isNewer(version, installed) }
    }
}

@Composable
internal fun rememberUpdates(): Updates {
    val context = LocalContext.current.applicationContext
    return remember(context) { Updates(context) }
}

private fun Context.isFromGooglePlay(): Boolean = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        packageManager.getInstallSourceInfo(packageName).installingPackageName == GOOGLE_PLAY
    } else {
        @Suppress("DEPRECATION")
        packageManager.getInstallerPackageName(packageName) == GOOGLE_PLAY
    }
} catch (_: PackageManager.NameNotFoundException) {
    false
}
