package com.futar.processing

interface NeuralDetector {
    data class Detection(
        val x: Float,
        val y: Float,
        val radius: Float,
        val confidence: Float
    )

    fun detect(yuvFrame: ByteArray, width: Int, height: Int): Detection?
    fun close()
}

/**
 * Stub ONNX detector. Wire to a real model by:
 * 1. Placing the .onnx file in app/src/main/assets/
 * 2. Loading via OrtEnvironment + OrtSession
 * 3. Preprocessing the frame as a float tensor
 * 4. Returning the highest-confidence detection
 */
class OnnxDetector(private val modelAssetPath: String) : NeuralDetector {
    override fun detect(yuvFrame: ByteArray, width: Int, height: Int): NeuralDetector.Detection? {
        // TODO: implement when model is available
        return null
    }

    override fun close() {
        // TODO: release OrtSession and OrtEnvironment
    }
}
