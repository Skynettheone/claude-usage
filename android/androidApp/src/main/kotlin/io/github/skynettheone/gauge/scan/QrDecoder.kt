package io.github.skynettheone.gauge.scan

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

/** Finds a QR code in the brightness plane of a camera frame. */
class QrDecoder {
    private val reader = QRCodeReader()
    private val hints = mapOf(DecodeHintType.TRY_HARDER to true)

    fun decode(luma: ByteArray, rowStride: Int, width: Int, height: Int): String? {
        val frame = PlanarYUVLuminanceSource(luma, rowStride, height, 0, 0, width, height, false)
        // A dark terminal shows the code light on dark.
        return read(frame) ?: read(frame.invert())
    }

    private fun read(source: LuminanceSource): String? = try {
        reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text
    } catch (_: ReaderException) {
        null
    }
}
