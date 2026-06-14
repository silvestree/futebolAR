package com.futar.processing

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer

class FrameAnalyzer(
    private val onResult: (NativeProcessor.FrameResult) -> Unit
) : ImageAnalysis.Analyzer {

    private var fps = 30f
    private var lastTimestampMs = 0L

    override fun analyze(image: ImageProxy) {
        val now = System.currentTimeMillis()
        if (lastTimestampMs > 0) {
            val delta = (now - lastTimestampMs).coerceAtLeast(1L)
            fps = (fps * 0.8f + (1000f / delta) * 0.2f)  // exponential moving average
        }
        lastTimestampMs = now

        val width  = image.width
        val height = image.height

        val yPlane  = image.planes[0]
        val uvPlane = image.planes[1]   // NV12: interleaved U,V

        val yBytes  = yPlane.buffer.toByteArray()
        val uvBytes = uvPlane.buffer.toByteArray()

        // Close before calling JNI so the buffer is still valid during analysis
        // but the image proxy can be reclaimed by CameraX after we copy the data.
        image.close()

        val raw    = NativeProcessor.nativeProcessFrame(yBytes, uvBytes, width, height, fps)
        val result = NativeProcessor.parseFrameResult(raw)
        onResult(result)
    }

    private fun ByteBuffer.toByteArray(): ByteArray {
        rewind()
        return ByteArray(remaining()).also { get(it) }
    }
}
