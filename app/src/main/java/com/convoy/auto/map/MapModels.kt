package com.convoy.auto.map

data class GeoPoint(
    val latitude: Double,
    val longitude: Double
)

data class RoadSegment(
    val start: GeoPoint,
    val end: GeoPoint,
    val isHighway: Boolean = false,
    val roadName: String = ""
)
