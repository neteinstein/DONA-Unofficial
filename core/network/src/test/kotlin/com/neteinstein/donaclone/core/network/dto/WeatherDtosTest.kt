package com.neteinstein.donaclone.core.network.dto

import com.neteinstein.donaclone.core.network.donaJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Open-Meteo's `/v1/forecast` reply for `current=temperature_2m,precipitation,cloud_cover,
 * wind_speed_10m,shortwave_radiation`. The fixture follows the service's documented format; it
 * wasn't captured from a live call.
 */
class WeatherDtosTest {
    private val json = donaJson()

    @Test
    fun `reads the current block, whole numbers included`() {
        val reply =
            """
            {
              "latitude": 41.16, "longitude": -8.63, "generationtime_ms": 0.07, "utc_offset_seconds": 0,
              "timezone": "GMT", "timezone_abbreviation": "GMT", "elevation": 92.0,
              "current_units": {
                "time": "iso8601", "interval": "seconds", "temperature_2m": "°C", "precipitation": "mm",
                "cloud_cover": "%", "wind_speed_10m": "km/h", "shortwave_radiation": "W/m²"
              },
              "current": {
                "time": "2026-12-10T16:45", "interval": 900, "temperature_2m": 13.4, "precipitation": 0.00,
                "cloud_cover": 75, "wind_speed_10m": 11.2, "shortwave_radiation": 42.0
              }
            }
            """.trimIndent()

        val current = json.decodeFromString(WeatherForecastDto.serializer(), reply).current!!

        assertEquals(13.4, current.temperature)
        assertEquals(0.0, current.precipitation)
        assertEquals(75.0, current.cloudCover)
        assertEquals(11.2, current.windSpeed)
        assertEquals(42.0, current.shortwaveRadiation)
    }

    @Test
    fun `a missing or null variable is read as not there`() {
        val reply = """{"current": {"time": "2026-12-10T16:45", "interval": 900, "cloud_cover": 100, "shortwave_radiation": null}}"""

        val current = json.decodeFromString(WeatherForecastDto.serializer(), reply).current!!

        assertEquals(100.0, current.cloudCover)
        assertNull(current.shortwaveRadiation)
        assertNull(current.temperature)
    }

    @Test
    fun `an error reply has no current weather`() {
        val reply = """{"error": true, "reason": "Daily API request limit exceeded. Please try again tomorrow."}"""

        assertNull(json.decodeFromString(WeatherForecastDto.serializer(), reply).current)
    }
}
