package dev.sudopy.signalmap.export

import android.graphics.Bitmap
import androidx.core.graphics.scale
import dev.sudopy.signalmap.map.close
import java.io.Closeable
import java.io.DataOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import kotlin.math.roundToInt

internal const val STREET_MAP_STACK_FILENAME = "SignalMap-street-map-combined.png"

/**
 * Writes full-resolution pages top to bottom, map against map with no gaps or
 * borders, without allocating a bitmap for the entire stack. Pages have
 * different aspects, so each is scaled to the widest page's width.
 */
internal class StreetMapStackPng(
    output: OutputStream,
    private val pageSizes: List<StreetMapPageSize>,
) : Closeable {
    private val output = DataOutputStream(output)
    private val width = pageSizes.maxOf { it.width }
    private val scaledHeights = pageSizes.map { (it.height.toDouble() * width / it.width).roundToInt().coerceAtLeast(1) }
    private val pixels = IntArray(width)
    private val row = ByteArray(1 + 4 * width)
    private var pagesWritten = 0
    private var finished = false

    init {
        require(pageSizes.isNotEmpty())
        val totalHeight = scaledHeights.sumOf { it.toLong() }
        require(totalHeight <= Int.MAX_VALUE)
        this.output.writeLong(0x89504E470D0A1A0AuL.toLong())
        val header = ByteBuffer.allocate(13).putInt(width).putInt(totalHeight.toInt())
            .put(8).put(6).put(0).put(0).put(0).array()
        chunk("IHDR", header, header.size)
    }

    private val deflater = Deflater(Deflater.BEST_SPEED)
    private val compressed = DeflaterOutputStream(
        object : OutputStream() {
            override fun write(value: Int) = error("Expected a block of compressed data")

            override fun write(bytes: ByteArray, offset: Int, length: Int) {
                if (length > 0) chunk("IDAT", bytes, length, offset)
            }
        },
        deflater,
        32 * 1024,
    )

    fun append(page: Bitmap) {
        check(!finished && pagesWritten < pageSizes.size)
        val expected = pageSizes[pagesWritten]
        require(page.width == expected.width && page.height == expected.height)
        val scaled = if (page.width == width) {
            page
        } else {
            page.scale(width, scaledHeights[pagesWritten])
        }
        try {
            row[0] = 1 // PNG Sub filter: store each channel's difference from the pixel to its left.
            for (y in 0 until scaled.height) {
                scaled.getPixels(pixels, 0, width, 0, y, width, 1)
                var left = 0
                var column = 1
                for (pixel in pixels) {
                    row[column++] = ((pixel ushr 16) - (left ushr 16)).toByte()
                    row[column++] = ((pixel ushr 8) - (left ushr 8)).toByte()
                    row[column++] = (pixel - left).toByte()
                    row[column++] = ((pixel ushr 24) - (left ushr 24)).toByte()
                    left = pixel
                }
                compressed.write(row)
            }
        } finally {
            if (scaled !== page) scaled.recycle()
        }
        pagesWritten++
    }

    fun finish() {
        check(!finished && pagesWritten == pageSizes.size)
        compressed.finish()
        chunk("IEND", ByteArray(0), 0)
        output.flush()
        finished = true
    }

    private fun chunk(type: String, data: ByteArray, length: Int, offset: Int = 0) {
        val name = type.encodeToByteArray()
        val crc = CRC32()
        crc.update(name)
        crc.update(data, offset, length)
        output.writeInt(length)
        output.write(name)
        output.write(data, offset, length)
        output.writeInt(crc.value.toInt())
    }

    override fun close() = deflater.end()
}
