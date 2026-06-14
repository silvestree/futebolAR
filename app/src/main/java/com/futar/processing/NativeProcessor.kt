package com.futar.processing

import android.util.Log

object NativeProcessor {

    private const val TAG = "NativeProcessor"

    init {
        try {
            System.loadLibrary("futar_native")
            nativeInit()
            Log.i(TAG, "Native library loaded and initialized")
        } catch (e: UnsatisfiedLinkError) {
            Log.e(TAG, "Failed to load native library", e)
        }
    }

    private external fun nativeInit()

    external fun nativeProcessFrame(
        yPlane: ByteArray,
        uvPlane: ByteArray,
        width: Int,
        height: Int,
        fps: Float
    ): FloatArray

    external fun nativeSetGoalCorners(corners: FloatArray)
    external fun nativeGetHomography(): DoubleArray
    external fun nativeResetShot()
    external fun nativeSetBallHsvRange(hsvRange: FloatArray)

    /**
     * Sample the HSV color of the ball at [cx,cy] with [sampleRadius] in the given frame.
     * Returns FloatArray[6] = [lH, lS, lV, uH, uS, uV].
     * Also stores [sampleRadius] as the expected ball radius for the detector.
     */
    external fun nativeSampleBallAtPoint(
        yPlane: ByteArray,
        uvPlane: ByteArray,
        width: Int,
        height: Int,
        cx: Float,
        cy: Float,
        sampleRadius: Float
    ): FloatArray

    data class FrameResult(
        val ballDetected:   Boolean,
        val ballX:          Float,
        val ballY:          Float,
        val velX:           Float,
        val velY:           Float,
        val entryX:         Float,
        val entryY:         Float,
        val speedKmh:       Float,
        val shotState:      Int,    // 0=IDLE 1=TRACKING 2=SHOT_DETECTED 3=SCORED
        val ballRadius:     Float,  // raio em pixels do frame
        val ballConfidence: Float,  // 0.0–1.0
        val trajectory:     List<Pair<Float, Float>>
    )

    fun parseFrameResult(raw: FloatArray): FrameResult = com.futar.processing.parseFrameResult(raw)
}
