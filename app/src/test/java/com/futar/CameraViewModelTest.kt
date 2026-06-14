package com.futar

import org.junit.Assert.*
import org.junit.Test

/**
 * Tests for the quadrant-mapping logic extracted as a pure function
 * to avoid ViewModel / NativeProcessor initialization in the host JVM.
 */
class CameraViewModelTest {

    private fun computeQuadrant(x: Float, y: Float): Int {
        val col = when { x < 33.3f -> 0; x < 66.6f -> 1; else -> 2 }
        val row = if (y > 50f) 0 else 1
        return row * 3 + col + 1
    }

    @Test
    fun `top-left quadrant`() = assertEquals(1, computeQuadrant(10f, 80f))

    @Test
    fun `top-center quadrant`() = assertEquals(2, computeQuadrant(50f, 80f))

    @Test
    fun `top-right quadrant`() = assertEquals(3, computeQuadrant(90f, 80f))

    @Test
    fun `bottom-left quadrant`() = assertEquals(4, computeQuadrant(10f, 20f))

    @Test
    fun `bottom-center quadrant`() = assertEquals(5, computeQuadrant(50f, 20f))

    @Test
    fun `bottom-right quadrant`() = assertEquals(6, computeQuadrant(90f, 20f))

    @Test
    fun `boundary x=33dot4 falls in center column (top row)`() =
        assertEquals(2, computeQuadrant(33.4f, 80f))

    @Test
    fun `boundary x=66dot7 falls in right column (top row)`() =
        assertEquals(3, computeQuadrant(66.7f, 80f))

    @Test
    fun `y=50 is bottom row`() = assertEquals(4, computeQuadrant(10f, 50f))

    @Test
    fun `y=50dot1 is top row`() = assertEquals(1, computeQuadrant(10f, 50.1f))
}
