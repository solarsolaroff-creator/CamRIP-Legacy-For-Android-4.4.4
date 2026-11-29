package com.vandal.camrip.legacy.data

data class Project(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val clipUri: String = "",
    val clipType: String = "", // video/image
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val durationMs: Long = 0L,
    val filter: String = "none",
    val filterIntensity: Float = 0.7f
)
