package dev.sudopy.signalmap.offline

import java.io.DataInputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Pin the bytes in a reviewed catalog before making a pack available for download. */
internal data class OfflineMapPack(val id: String, val sizeBytes: Long, val sha256: String) {
    init {
        require(id.matches(Regex("[a-z0-9][a-z0-9-]{0,63}")))
        require(sizeBytes in 127L..MAX_PACK_BYTES)
        require(sha256.matches(Regex("[a-f0-9]{64}")))
    }

    companion object {
        const val MAX_PACK_BYTES = 512L * 1024L * 1024L
    }
}

/** A partial file is never used as a map: the size, type and checksum must all match the catalog. */
internal fun hasValidOfflineMapBytes(file: File, pack: OfflineMapPack, checkActive: () -> Unit): Boolean {
    if (file.length() != pack.sizeBytes) return false
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val header = ByteArray(8)
        DataInputStream(input).readFully(header)
        if (!isPmTilesV3(header)) return false
        digest.update(header)
        val buffer = ByteArray(128 * 1024)
        while (true) {
            checkActive()
            val count = input.read(buffer)
            if (count == -1) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) } == pack.sha256
}

internal fun publishOfflineMapPack(directory: File, pending: File, pack: OfflineMapPack, checkActive: () -> Unit): File {
    val target = File(directory, "${pack.id}.pmtiles")
    checkActive()
    Files.move(pending.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    return target
}

internal fun isPmTilesV3(header: ByteArray): Boolean = header.copyOfRange(0, 7).contentEquals("PMTiles".encodeToByteArray()) && header[7] == 3.toByte()
