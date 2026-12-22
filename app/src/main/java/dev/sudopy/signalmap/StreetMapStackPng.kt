package dev.sudopy.signalmap

import android.graphics.Bitmap
import java.io.Closeable
import java.io.DataOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

internal const val STREET_MAP_STACK_FILENAME = "SignalMap-street-map-combined.png"

/** Writes full-resolution pages top to bottom without allocating a bitmap for the entire stack. */
internal class StreetMapStackPng(
    output: OutputStream,
    private val pageCount: Int,
    private val width: Int = STREET_MAP_IMAGE_WIDTH,
    private val pageHeight: Int = STREET_MAP_IMAGE_HEIGHT,
) : Closeable {
    private val output = DataOutputStream(output)
    private val pixels = IntArray(width)
    private val row = ByteArray(1 + 4 * width)
    private var pagesWritten = 0
    private var finished = false

    init {
        require(pageCount > 0)
        this.output.writeLong(0x89504E470D0A1A0AuL.toLong())
        val header = ByteBuffer.allocate(13).putInt(width).putInt(Math.multiplyExact(pageCount, pageHeight))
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
        check(!finished && pagesWritten < pageCount)
        require(page.width == width && page.height == pageHeight)
        row[0] = 1 // PNG Sub filter: store each channel's difference from the pixel to its left.
        for (y in 0 until pageHeight) {
            page.getPixels(pixels, 0, width, 0, y, width, 1)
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
        pagesWritten++
    }

    fun finish() {
        check(!finished && pagesWritten == pageCount)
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
