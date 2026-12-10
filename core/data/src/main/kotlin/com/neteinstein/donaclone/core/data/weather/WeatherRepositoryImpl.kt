package com.neteinstein.donaclone.core.data.weather

import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.repository.WeatherRepository
import com.neteinstein.donaclone.core.model.CurrentWeather
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.WeatherMeasure
import com.neteinstein.donaclone.core.network.api.WeatherApi
import com.neteinstein.donaclone.core.network.dto.WeatherCurrentDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.round

/**
 * [WeatherRepository] backed by Open-Meteo ([WeatherApi]). Every failure, from no internet to the
 * service turning the request down, comes back as [DonaFailure.Unreachable]: whatever went wrong,
 * the weather isn't known right now and it's worth trying again in a moment.
 */
class WeatherRepositoryImpl(
    private val api: WeatherApi,
) : WeatherRepository {
    override suspend fun currentWeather(location: GeoPoint): DonaResult<CurrentWeather> =
        withContext(Dispatchers.IO) {
            try {
                val current =
                    api.getForecast(latitude = coarse(location.latitude), longitude = coarse(location.longitude)).current
                        ?: return@withContext unavailable(cause = null)
                DonaResult.Success(current.toDomain())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                unavailable(cause = e)
            }
        }

    private fun unavailable(cause: Throwable?): DonaResult.Error =
        DonaResult.Error(DonaFailure.Unreachable("Couldn't get the weather for the house. Is the phone online?", cause))

    private fun WeatherCurrentDto.toDomain(): CurrentWeather =
        CurrentWeather(
            buildMap {
                cloudCover?.let { put(WeatherMeasure.CLOUD_COVER, it) }
                shortwaveRadiation?.let { put(WeatherMeasure.SUNLIGHT, it) }
                temperature?.let { put(WeatherMeasure.TEMPERATURE, it) }
                precipitation?.let { put(WeatherMeasure.RAIN, it) }
                windSpeed?.let { put(WeatherMeasure.WIND, it) }
            },
        )

    private companion object {
        /** Two decimal places, about a kilometre: all a forecast can tell apart, and it keeps
         * the house's exact position on the phone. */
        fun coarse(degrees: Double): Double = round(degrees * 100) / 100
    }
}
