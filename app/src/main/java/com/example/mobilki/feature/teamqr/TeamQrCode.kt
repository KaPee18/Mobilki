package com.example.mobilki.feature.teamqr

import com.example.mobilki.domain.providerId
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import java.nio.ByteBuffer

internal object TeamQrCode {
    private const val PREFIX = "mobilki:team:v1:"
    private const val PROVIDER_PREFIX = "football-data:"

    fun teamId(payload: String): Int? {
        val prefix = PREFIX + PROVIDER_PREFIX
        if (!payload.startsWith(prefix) || payload.length > prefix.length + 10) return null
        val id = payload.substring(prefix.length).toIntOrNull()?.takeIf { it > 0 } ?: return null
        return id.takeIf { payload == PREFIX + providerId(it) }
    }

    fun image(id: String): BitMatrix {
        val payload = PREFIX + id
        require(teamId(payload) != null)
        return QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0)
    }
}

/** CameraX delivers YUV frames. Only the luminance plane is needed for a black-and-white code. */
internal class QrFrameReader {
    private val reader = QRCodeReader()
    private var luminance = ByteArray(0)

    fun read(buffer: ByteBuffer, width: Int, height: Int, rowStride: Int): String? {
        val start = buffer.position()
        if (luminance.size != width * height) luminance = ByteArray(width * height)
        if (rowStride == width) {
            buffer.get(luminance)
        } else {
            for (row in 0 until height) {
                buffer.position(start + row * rowStride)
                buffer.get(luminance, row * width, width)
            }
        }
        val source = PlanarYUVLuminanceSource(luminance, width, height, 0, 0, width, height, false)
        return try {
            reader.decode(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: ReaderException) {
            null // Most frames have no readable QR code.
        }
    }
}
