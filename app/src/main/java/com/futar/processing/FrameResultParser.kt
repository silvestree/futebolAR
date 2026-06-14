package com.futar.processing

// Float array layout produzido pelo JNI (jni_bridge.cpp):
//  [0]  ballDetected   [1]  ballX        [2]  ballY
//  [3]  velX           [4]  velY
//  [5]  entryX         [6]  entryY       [7]  speedKmh
//  [8]  shotState      [9]  ballRadius   [10] ballConfidence
//  [11] trajLen        [12+] pares (x,y)
fun parseFrameResult(raw: FloatArray): NativeProcessor.FrameResult {
    if (raw.size < 12) {
        return NativeProcessor.FrameResult(
            ballDetected   = false,
            ballX          = 0f,
            ballY          = 0f,
            velX           = 0f,
            velY           = 0f,
            entryX         = -1f,
            entryY         = -1f,
            speedKmh       = 0f,
            shotState      = 0,
            ballRadius     = 0f,
            ballConfidence = 0f,
            trajectory     = emptyList()
        )
    }
    val trajLen = raw[11].toInt().coerceAtLeast(0)
    val traj = (0 until trajLen).mapNotNull { i ->
        val idx = 12 + i * 2
        if (idx + 1 < raw.size) Pair(raw[idx], raw[idx + 1]) else null
    }
    return NativeProcessor.FrameResult(
        ballDetected   = raw[0] > 0.5f,
        ballX          = raw[1],
        ballY          = raw[2],
        velX           = raw[3],
        velY           = raw[4],
        entryX         = raw[5],
        entryY         = raw[6],
        speedKmh       = raw[7],
        shotState      = raw[8].toInt(),
        ballRadius     = raw[9],
        ballConfidence = raw[10],
        trajectory     = traj
    )
}
