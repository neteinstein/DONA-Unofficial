package com.neteinstein.donaclone.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Open-Meteo's `/v1/forecast` reply, as far as the app reads it. */
@Serializable
data class WeatherForecastDto(
    val current: WeatherCurrentDto? = null,
)

/**
 * The `current` block: each variable asked for, in Open-Meteo's default units. Every one is
 * optional, so a variable the service leaves out for a place costs that reading, not the reply.
 */
@Serializable
data class WeatherCurrentDto(
    /** Air temperature 2 m above the ground, °C. */
    @SerialName("temperature_2m") val temperature: Double? = null,
    /** Rain, showers and snow over the preceding 15 minutes, mm. */
    val precipitation: Double? = null,
    /** Total cloud cover, %. */
    @SerialName("cloud_cover") val cloudCover: Double? = null,
    /** Wind speed 10 m above the ground, km/h. */
    @SerialName("wind_speed_10m") val windSpeed: Double? = null,
    /** Sunlight reaching the ground, averaged over the preceding 15 minutes, W/m². */
    @SerialName("shortwave_radiation") val shortwaveRadiation: Double? = null,
)
