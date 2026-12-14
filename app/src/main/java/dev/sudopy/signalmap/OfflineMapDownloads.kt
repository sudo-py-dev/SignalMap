package dev.sudopy.signalmap

import java.io.File
import java.net.HttpURLConnection
import java.net.URI

/** Only catalog entries with a pinned release URL and digest can reach the network. */
internal data class MapPackDownload(val pack: OfflineMapPack, val publicUrl: URI) {
    init {
        require(publicUrl.isOfficialMapAsset()) { "Unexpected offline map asset URL" }
    }
}

private fun URI.isOfficialMapAsset(): Boolean = scheme == "https" && host == "github.com" &&
    port == -1 && userInfo == null && query == null && fragment == null &&
    path.matches(Regex("/sudo-py-dev/SignalMap/releases/download/map-data-[a-zA-Z0-9._-]+/[a-zA-Z0-9._-]+[.]pmtiles"))

/** Caller owns the button, progress state and background dispatcher. No browsing coordinates are used. */
internal fun downloadOfflineMapPack(
    directory: File,
    entry: MapPackDownload,
    checkActive: () -> Unit = {},
    progress: (Int) -> Unit = {},
): File {
    var url = entry.publicUrl
    repeat(4) {
        checkActive()
        val connection = url.toURL().openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "SignalMap-MapPackDownloader")
        try {
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val length = connection.contentLengthLong
                    check(length < 0 || length == entry.pack.sizeBytes) { "Unexpected map pack response size" }
                    return installOfflineMapPack(directory, entry.pack, connection.inputStream, checkActive, progress)
                }

                HttpURLConnection.HTTP_MOVED_PERM,
                HttpURLConnection.HTTP_MOVED_TEMP,
                303,
                307,
                308,
                -> {
                    val next = url.resolve(checkNotNull(connection.getHeaderField("Location")))
                    check(next.isOfficialMapAsset() || next.isGitHubAssetHost()) { "Unexpected map pack redirect" }
                    url = next
                }

                else -> error("Map pack download failed (${connection.responseCode})")
            }
        } finally {
            connection.disconnect()
        }
    }
    error("Too many map pack redirects")
}

private fun URI.isGitHubAssetHost(): Boolean = scheme == "https" &&
    host in setOf("release-assets.githubusercontent.com", "objects.githubusercontent.com") &&
    port == -1 && userInfo == null && fragment == null
