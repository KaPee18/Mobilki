package com.example.mobilki

import com.example.mobilki.domain.providerId
import com.example.mobilki.feature.teamqr.QrFrameReader
import com.example.mobilki.feature.teamqr.TeamQrCode
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer

class TeamQrCodeTest {
    @Test fun `shared image can be read from a rotated camera frame with padded rows`() {
        val matrix = TeamQrCode.image(providerId(81))
        val moduleSize = 6
        val size = matrix.width * moduleSize
        val stride = size + 8
        val leadingBytes = 3
        val frame = ByteBuffer.allocate(leadingBytes + stride * (size - 1) + size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val dark = matrix[y / moduleSize, (size - 1 - x) / moduleSize]
                frame.put(leadingBytes + y * stride + x, if (dark) 0 else 255.toByte())
            }
        }
        frame.position(leadingBytes)

        val decoded = QrFrameReader().read(frame, size, size, stride)
        assertEquals("mobilki:team:v1:football-data:81", decoded)
        assertEquals(81, TeamQrCode.teamId(checkNotNull(decoded)))
    }

    @Test fun `only canonical positive team identifiers for this app can be imported`() {
        listOf("https://example.com", "football-data:81", "mobilki:team:v2:football-data:81",
            "mobilki:team:v1:football-data:0", "mobilki:team:v1:football-data:-81",
            "mobilki:team:v1:football-data:081", "mobilki:team:v1:football-data:2147483648",
            "mobilki:team:v1:football-data:81?x=1").forEach { assertNull(it, TeamQrCode.teamId(it)) }
    }
}
