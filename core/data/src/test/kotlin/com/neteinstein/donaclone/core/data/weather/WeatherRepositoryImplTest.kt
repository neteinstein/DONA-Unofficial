package com.neteinstein.donaclone.core.data.weather

import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.model.CurrentWeather
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.WeatherMeasure
import com.neteinstein.donaclone.core.network.api.WeatherApi
import com.neteinstein.donaclone.core.network.dto.WeatherCurrentDto
import com.neteinstein.donaclone.core.network.dto.WeatherForecastDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class WeatherRepositoryImplTest {
    private val api = mockk<WeatherApi>()
    private val repository = WeatherRepositoryImpl(api)
    private val house = GeoPoint(41.157944, -8.629105)

    @Test
    fun `maps each variable to its measure`() =
        runTest {
            coEvery { api.getForecast(any(), any(), any()) } returns
                WeatherForecastDto(
                    WeatherCurrentDto(
                        temperature = 14.2,
                        precipitation = 0.3,
                        cloudCover = 75.0,
                        windSpeed = 12.6,
                        shortwaveRadiation = 118.0,
                    ),
                )

            val result = repository.currentWeather(house)

            assertEquals(
                CurrentWeather(
                    mapOf(
                        WeatherMeasure.CLOUD_COVER to 75.0,
                        WeatherMeasure.SUNLIGHT to 118.0,
                        WeatherMeasure.TEMPERATURE to 14.2,
                        WeatherMeasure.RAIN to 0.3,
                        WeatherMeasure.WIND to 12.6,
                    ),
                ),
                (result as DonaResult.Success).data,
            )
        }

    @Test
    fun `the service is only told where the house is to about a kilometre`() =
        runTest {
            coEvery { api.getForecast(any(), any(), any()) } returns WeatherForecastDto(WeatherCurrentDto())

            repository.currentWeather(house)

            coVerify { api.getForecast(latitude = 41.16, longitude = -8.63, current = WeatherApi.CURRENT_VARIABLES) }
        }

    @Test
    fun `a variable the service leaves out is just a reading that isn't there`() =
        runTest {
            coEvery { api.getForecast(any(), any(), any()) } returns WeatherForecastDto(WeatherCurrentDto(cloudCover = 10.0))

            val weather = (repository.currentWeather(house) as DonaResult.Success).data

            assertEquals(10.0, weather[WeatherMeasure.CLOUD_COVER])
            assertNull(weather[WeatherMeasure.SUNLIGHT])
        }

    @Test
    fun `no internet, or a reply with no current weather, is the weather being unreachable`() =
        runTest {
            coEvery { api.getForecast(any(), any(), any()) } throws IOException("offline")
            assertTrue((repository.currentWeather(house) as DonaResult.Error).failure is DonaFailure.Unreachable)

            coEvery { api.getForecast(any(), any(), any()) } returns WeatherForecastDto(current = null)
            assertTrue((repository.currentWeather(house) as DonaResult.Error).failure is DonaFailure.Unreachable)
        }
}
