package dev.sudopy.signalmap.offline

import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

/** Only catalog entries with a pinned release URL and digest can reach the network. */
internal data class MapPackDownload(val pack: OfflineMapPack, val publicUrl: URI) {
    init {
        require(publicUrl.isOfficialMapAsset()) { "Unexpected offline map asset URL" }
    }
}

private fun URI.isOfficialMapAsset(): Boolean = scheme == "https" && host == "github.com" &&
    port == -1 && userInfo == null && query == null && fragment == null &&
    path.matches(Regex("/sudo-py-dev/SignalMap/releases/download/map-data-[a-zA-Z0-9._-]+/[a-zA-Z0-9._-]+[.]pmtiles"))

/** Only one foreground service writes these checkpoints. Final files still require full verification. */
internal fun downloadOfflineMapPack(
    directory: File,
    entry: MapPackDownload,
    checkActive: () -> Unit = {},
    progress: (Int) -> Unit = {},
): File = resumeMapPack(directory, entry.pack, checkActive, progress) { offset, tag ->
    openMapResponse(entry.publicUrl, offset, tag, checkActive)
}

internal fun resumeMapPack(
    directory: File,
    pack: OfflineMapPack,
    checkActive: () -> Unit = {},
    progress: (Int) -> Unit = {},
    open: (Long, String?) -> HttpURLConnection,
): File {
    val staging = File(directory, "downloads")
    check(staging.isDirectory || staging.mkdirs()) { "Cannot open map download storage" }
    // A catalog revision never reuses a previous revision's partial bytes.
    val checkpoint = File(staging, pack.id)
    val pending = File(checkpoint, "${pack.sha256}.part")
    val validator = File(checkpoint, "${pack.sha256}.etag")
    check(checkpoint.isDirectory || checkpoint.mkdirs()) { "Cannot open download checkpoint" }
    checkpoint.listFiles().orEmpty().filter { it != pending && it != validator }.forEach { it.delete() }
    fun reset() {
        check(!pending.exists() || pending.delete()) { "Cannot replace map download checkpoint" }
        validator.delete()
    }
    fun installOrReset(valid: Boolean = hasValidOfflineMapBytes(pending, pack, checkActive)): File? {
        if (!valid) {
            reset()
            return null
        }
        val target = publishOfflineMapPack(directory, pending, pack, checkActive)
        validator.delete()
        progress(100)
        return target
    }
    if (pending.length() == pack.sizeBytes) installOrReset()?.let { return it }
    repeat(2) { attempt ->
        checkActive()
        val tag = validator.takeIf { it.isFile && it.length() in 2L..256L }?.readText()?.strongTag()
        val offset = pending.length().takeIf { tag != null && it in 1 until pack.sizeBytes } ?: 0L
        if (offset == 0L) reset()
        val connection = open(offset, tag.takeIf { offset > 0 })
        try {
            val code = connection.responseCode
            val receivedTag = connection.getHeaderField("ETag")?.strongTag()
            val append = offset > 0 && code == HttpURLConnection.HTTP_PARTIAL && receivedTag == tag &&
                connection.getHeaderField("Content-Range") == "bytes $offset-${pack.sizeBytes - 1}/${pack.sizeBytes}" &&
                (connection.contentLengthLong < 0L || connection.contentLengthLong == pack.sizeBytes - offset)
            if (offset > 0 && !append && (code == HttpURLConnection.HTTP_PARTIAL || code == 416)) {
                reset()
                return@repeat
            }
            check(append || code == HttpURLConnection.HTTP_OK) { "Map pack download failed ($code)" }
            val encoding = connection.getHeaderField("Content-Encoding")
            check(encoding == null || encoding.equals("identity", ignoreCase = true)) { "Unexpected map pack content encoding" }
            if (!append) {
                check(connection.contentLengthLong < 0 || connection.contentLengthLong == pack.sizeBytes) { "Unexpected map pack response size" }
                reset()
                if (receivedTag != null) validator.writeText(receivedTag)
            }
            // A full response can be verified while writing it. Resumes must verify the saved prefix too.
            val digest = if (append) null else MessageDigest.getInstance("SHA-256")
            val header = if (append) null else ByteArray(8)
            var bytes = if (append) offset else 0L
            var reported = minOf(99, (bytes * 100 / pack.sizeBytes).toInt())
            progress(reported)
            connection.inputStream.use { input ->
                java.io.FileOutputStream(pending, append).buffered().use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        checkActive()
                        val count = input.read(buffer)
                        if (count == -1) break
                        if (bytes + count > pack.sizeBytes) {
                            // Never publish these bytes; try a clean copy on the next request.
                            throw OversizeMapResponse()
                        }
                        output.write(buffer, 0, count)
                        digest?.update(buffer, 0, count)
                        if (header != null && bytes < header.size) {
                            val start = bytes.toInt()
                            buffer.copyInto(header, start, 0, minOf(count, header.size - start))
                        }
                        bytes += count
                        val percent = minOf(99, (bytes * 100 / pack.sizeBytes).toInt())
                        if (percent > reported) {
                            reported = percent
                            progress(percent)
                        }
                    }
                }
            }
            check(bytes == pack.sizeBytes) { "Incomplete map pack" }
            val installed = if (digest != null && header != null) {
                installOrReset(isPmTilesV3(header) && pack.sha256 == digest.digest().joinToString("") { "%02x".format(it) })
            } else {
                installOrReset()
            }
            installed?.let { return it }
            check(append && attempt == 0) { "Map pack checksum does not match" }
        } catch (error: OversizeMapResponse) {
            reset()
            throw error
        } finally {
            connection.disconnect()
        }
    }
    error("Could not verify the map pack")
}

private class OversizeMapResponse : java.io.IOException("Map pack exceeds catalog size")

private fun String.strongTag(): String? = takeIf {
    it.length in 2..256 && it.first() == '"' && it.last() == '"' && it.substring(1, it.lastIndex).all { ch -> ch in '!'..'~' && ch != '"' }
}

private fun openMapResponse(initial: URI, offset: Long, tag: String?, checkActive: () -> Unit): HttpURLConnection {
    var url = initial
    repeat(4) {
        checkActive()
        val connection = url.toURL().openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "SignalMap-MapPackDownloader")
        connection.setRequestProperty("Accept-Encoding", "identity")
        if (offset > 0) {
            connection.setRequestProperty("Range", "bytes=$offset-")
            connection.setRequestProperty("If-Range", requireNotNull(tag))
        }
        var keep = false
        try {
            when (connection.responseCode) {
                301, 302, 303, 307, 308 -> {
                    val next = url.resolve(checkNotNull(connection.getHeaderField("Location")))
                    check(next.isOfficialMapAsset() || next.isGitHubAssetHost()) { "Unexpected map pack redirect" }
                    url = next
                }

                else -> {
                    keep = true
                    return connection
                }
            }
        } finally {
            if (!keep) connection.disconnect()
        }
    }
    error("Too many map pack redirects")
}

private fun URI.isGitHubAssetHost(): Boolean = scheme == "https" &&
    host in setOf("release-assets.githubusercontent.com", "objects.githubusercontent.com") &&
    port == -1 && userInfo == null && fragment == null
