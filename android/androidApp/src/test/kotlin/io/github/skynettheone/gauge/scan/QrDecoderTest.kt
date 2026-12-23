package io.github.skynettheone.gauge.scan

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QrDecoderTest {
    private val code = "cuw1:https://gauge.example.workers.dev#made-up-key-made-up-key-made-up-key"
    private val width = 640
    private val height = 480
    private val stride = 704 // cameras pad each row

    private fun frame(dark: Int, light: Int): ByteArray {
        val qr = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 320, 320)
        return ByteArray(stride * height) { i ->
            val x = i % stride - 160
            val y = i / stride - 80
            (if (x in 0 until 320 && y in 0 until 320 && qr[x, y]) dark else light).toByte()
        }
    }

    @Test
    fun readsADarkCodeOnALightScreen() = assertEquals(code, QrDecoder().decode(frame(20, 230), stride, width, height))

    @Test
    fun readsALightCodeOnADarkTerminal() = assertEquals(code, QrDecoder().decode(frame(230, 20), stride, width, height))

    @Test
    fun anEmptyFrameIsNotACode() = assertNull(QrDecoder().decode(ByteArray(stride * height), stride, width, height))
}
