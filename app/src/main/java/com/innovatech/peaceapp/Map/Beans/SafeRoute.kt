package com.innovatech.peaceapp.Map.Beans

// Contrato con el AIService (POST api/v1/ai/safe-route)

data class AiCoordinate(
    val latitude: Double,
    val longitude: Double
)

data class SafeRouteRequest(
    val origin: AiCoordinate,
    val destination: AiCoordinate
)

data class ZoneAlert(
    val zone: String?,
    val latitude: Double,
    val longitude: Double,
    val totalReports: Int,
    val topType: String?,
    val distanceMeters: Int,
    val severity: String?,
    val note: String?
)

data class SafeRouteResponse(
    val overallRisk: String?,
    val totalIncidentsOnRoute: Int,
    val zonesOnRoute: Int,
    val alerts: List<ZoneAlert>?,
    val aiMessage: String?,
    val provider: String?
)
