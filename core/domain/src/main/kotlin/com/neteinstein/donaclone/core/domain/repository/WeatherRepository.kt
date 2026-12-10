package com.neteinstein.donaclone.core.domain.repository

import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.model.CurrentWeather
import com.neteinstein.donaclone.core.model.GeoPoint

/**
 * The weather outside, from an online forecast service rather than the hub: the one thing
 * automations look up that isn't the phone's or the house's own. Needs the internet, not the hub.
 */
interface WeatherRepository {
    /** The weather at [location] right now. Only roughly where: the service is told the place
     * to the nearest kilometre or so, which is as fine as a forecast gets anyway. */
    suspend fun currentWeather(location: GeoPoint): DonaResult<CurrentWeather>
}
