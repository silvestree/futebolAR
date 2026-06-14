package com.futar

import com.futar.processing.NativeProcessor
import com.futar.processing.parseFrameResult
import org.junit.Assert.*
import org.junit.Test

/**
 * Tests for the pure parseFrameResult function.
 * Array layout (12 header + N*2 trajectory):
 *  [0]=ballDetected [1]=ballX [2]=ballY [3]=velX [4]=velY
 *  [5]=entryX [6]=entryY [7]=speedKmh [8]=shotState
 *  [9]=ballRadius [10]=ballConfidence [11]=trajLen [12+]=pairs
 */
class NativeProcessorParserTest {

    private fun emptyRaw() = FloatArray(12)

    @Test
    fun `short array returns safe defaults`() {
        val result = parseFrameResult(FloatArray(0))
        assertFalse(result.ballDetected)
        assertEquals(0f, result.speedKmh, 0.001f)
        assertTrue(result.trajectory.isEmpty())
        assertEquals(0, result.shotState)
        assertEquals(0f, result.ballRadius, 0.001f)
        assertEquals(0f, result.ballConfidence, 0.001f)
    }

    @Test
    fun `array smaller than 12 returns safe defaults`() {
        val result = parseFrameResult(FloatArray(11))
        assertFalse(result.ballDetected)
        assertTrue(result.trajectory.isEmpty())
    }

    @Test
    fun `decodes ball detection flag and position`() {
        val raw = emptyRaw()
        raw[0] = 1f
        raw[1] = 320f
        raw[2] = 240f
        raw[7] = 55.5f
        raw[8] = 1f  // TRACKING

        val result = parseFrameResult(raw)
        assertTrue(result.ballDetected)
        assertEquals(320f, result.ballX, 0.001f)
        assertEquals(240f, result.ballY, 0.001f)
        assertEquals(55.5f, result.speedKmh, 0.001f)
        assertEquals(1, result.shotState)
        assertTrue(result.trajectory.isEmpty())
    }

    @Test
    fun `decodes ball radius and confidence`() {
        val raw = emptyRaw()
        raw[0]  = 1f
        raw[9]  = 22.5f   // ballRadius
        raw[10] = 0.87f   // ballConfidence

        val result = parseFrameResult(raw)
        assertEquals(22.5f, result.ballRadius, 0.001f)
        assertEquals(0.87f, result.ballConfidence, 0.001f)
    }

    @Test
    fun `decodes trajectory points`() {
        val raw = FloatArray(12 + 3 * 2)
        raw[11] = 3f          // trajLen now at index 11
        raw[12] = 10f; raw[13] = 20f
        raw[14] = 30f; raw[15] = 40f
        raw[16] = 50f; raw[17] = 60f

        val result = parseFrameResult(raw)
        assertEquals(3, result.trajectory.size)
        assertEquals(10f, result.trajectory[0].first,  0.001f)
        assertEquals(20f, result.trajectory[0].second, 0.001f)
        assertEquals(50f, result.trajectory[2].first,  0.001f)
        assertEquals(60f, result.trajectory[2].second, 0.001f)
    }

    @Test
    fun `handles partial trajectory gracefully (no crash)`() {
        val raw = FloatArray(12 + 3 * 2)
        raw[11] = 5f  // claims 5 but only 3 pairs fit
        raw[12] = 1f; raw[13] = 2f
        raw[14] = 3f; raw[15] = 4f
        raw[16] = 5f; raw[17] = 6f

        val result = parseFrameResult(raw)
        assertTrue(result.trajectory.size <= 3)
    }

    @Test
    fun `ball not detected when flag is zero`() {
        assertFalse(parseFrameResult(emptyRaw()).ballDetected)
    }

    @Test
    fun `SCORED state is 3 with valid entry point`() {
        val raw = emptyRaw()
        raw[0] = 1f
        raw[5] = 45.3f
        raw[6] = 70.0f
        raw[7] = 88f
        raw[8] = 3f  // SCORED

        val result = parseFrameResult(raw)
        assertEquals(3, result.shotState)
        assertEquals(45.3f, result.entryX, 0.001f)
        assertEquals(70.0f, result.entryY, 0.001f)
    }

    @Test
    fun `entry point defaults to -1 when not scored`() {
        val raw = emptyRaw()
        raw[5] = -1f
        raw[6] = -1f

        val result = parseFrameResult(raw)
        assertEquals(-1f, result.entryX, 0.001f)
        assertEquals(-1f, result.entryY, 0.001f)
    }

    @Test
    fun `velocity fields are decoded`() {
        val raw = emptyRaw()
        raw[3] = 5.5f
        raw[4] = -3.2f

        val result = parseFrameResult(raw)
        assertEquals(5.5f,  result.velX, 0.001f)
        assertEquals(-3.2f, result.velY, 0.001f)
    }
}
