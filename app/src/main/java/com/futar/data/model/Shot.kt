package com.futar.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "shots")
data class Shot(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestamp: Long,
    val entryX: Float,
    val entryY: Float,
    val speedKmh: Float,
    val quadrant: Int,
    val scored: Boolean,
    val videoThumbnailPath: String? = null
)
