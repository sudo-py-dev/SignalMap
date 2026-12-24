package dev.sudopy.signalmap.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

private const val LATEST_RELEASE = "https://api.github.com/repos/sudo-py-dev/SignalMap/releases/latest"
private const val DOWNLOADS = "https://github.com/sudo-py-dev/SignalMap/releases/download/"
private const val TIMEOUT_MS = 15_000

/** A published version and the link to its APK. */
internal data class AppUpdate(val version: String, val link: String)

/** The newest version on GitHub, or null when it has no app to download. */
internal suspend fun loadNewestVersion(): AppUpdate? = withContext(Dispatchers.IO) {
    val connection = URI(LATEST_RELEASE).toURL().openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.setRequestProperty("User-Agent", "SignalMap")
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("GitHub answered ${connection.responseCode}")
        readRelease(connection.inputStream.bufferedReader().use { it.readText() })
    } finally {
        connection.disconnect()
    }
}

/** Only a normal version tag, and only an APK from this app's own releases. */
internal fun readRelease(json: String): AppUpdate? {
    val release = JSONObject(json)
    val version = release.optString("tag_name").removePrefix("v").takeIf { it.matches(Regex("""\d+(\.\d+)+""")) } ?: return null
    val files = release.optJSONArray("assets") ?: return null
    val link = (0 until files.length()).map { files.getJSONObject(it).optString("browser_download_url") }
        .firstOrNull { it.startsWith(DOWNLOADS) && it.endsWith(".apk") } ?: return null
    return AppUpdate(version, link)
}

/** Compares by number, so 0.3.10 is newer than 0.3.9. A final version is newer than its own beta. */
internal fun isNewer(version: String, installed: String): Boolean {
    val new = version.numbers()
    val old = installed.numbers()
    val difference = (0 until maxOf(new.size, old.size)).map { new.getOrElse(it) { 0 }.compareTo(old.getOrElse(it) { 0 }) }.firstOrNull { it != 0 }
    return if (difference == null) "-beta" in installed && "-beta" !in version else difference > 0
}

private fun String.numbers(): List<Int> = substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
