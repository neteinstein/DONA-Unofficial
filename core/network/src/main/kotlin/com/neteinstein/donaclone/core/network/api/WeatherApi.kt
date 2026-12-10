package com.neteinstein.donaclone.core.network.api

import com.neteinstein.donaclone.core.network.dto.WeatherForecastDto
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Boundary to [Open-Meteo](https://open-meteo.com)'s forecast API, which app automations' weather
 * conditions read the current weather from. Free, with no account or key; the only thing it's
 * told is a place. The one outside service the app asks about the house, and only for an
 * automation the user gave a weather condition.
 */
interface WeatherApi {
    /** [current] is a comma-separated list of the variables wanted, named as in [WeatherCurrentDto]. */
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = CURRENT_VARIABLES,
    ): WeatherForecastDto

    companion object {
        const val BASE_URL = "https://api.open-meteo.com/"
        const val CURRENT_VARIABLES = "temperature_2m,precipitation,cloud_cover,wind_speed_10m,shortwave_radiation"
    }
}
