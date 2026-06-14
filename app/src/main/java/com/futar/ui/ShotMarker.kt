package com.futar.ui

enum class ShotType { GOL, TRAVE, FORA }

data class ShotMarker(
    val entryX: Float,   // percentual 0-100, pode estar fora desse range
    val entryY: Float,
    val type:   ShotType
)
