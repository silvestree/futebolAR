package com.futar

import com.futar.data.model.Shot
import org.junit.Assert.*
import org.junit.Test

class ShotModelTest {

    @Test
    fun `Shot entity defaults id to zero`() {
        val shot = Shot(
            timestamp = 1000L,
            entryX    = 50f,
            entryY    = 75f,
            speedKmh  = 80f,
            quadrant  = 2,
            scored    = true
        )
        assertEquals(0L, shot.id)
    }

    @Test
    fun `Shot videoThumbnailPath is nullable`() {
        val shot = Shot(
            timestamp = 1000L,
            entryX    = 50f,
            entryY    = 50f,
            speedKmh  = 60f,
            quadrant  = 5,
            scored    = false
        )
        assertNull(shot.videoThumbnailPath)
    }

    @Test
    fun `Shot with path stores it correctly`() {
        val shot = Shot(
            timestamp          = 1000L,
            entryX             = 20f,
            entryY             = 80f,
            speedKmh           = 90f,
            quadrant           = 1,
            scored             = true,
            videoThumbnailPath = "/storage/shot_01.jpg"
        )
        assertEquals("/storage/shot_01.jpg", shot.videoThumbnailPath)
    }

    @Test
    fun `Shot data class equality works`() {
        val a = Shot(id = 1L, timestamp = 100L, entryX = 50f, entryY = 50f,
            speedKmh = 70f, quadrant = 5, scored = true)
        val b = a.copy()
        assertEquals(a, b)
    }
}
