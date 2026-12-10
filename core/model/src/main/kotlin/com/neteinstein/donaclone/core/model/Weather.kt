package com.neteinstein.donaclone.core.model

/** What a weather condition can look at. Each has one unit, the one the forecast is asked for. */
enum class WeatherMeasure {
    /** How much of the sky is covered, 0-100%. */
    CLOUD_COVER,

    /** How strongly the sun is shining on the ground, in W/m²: nothing at night, a few dozen
     * under heavy cloud or around dusk, several hundred in full sun. The closest thing the
     * forecast has to a light sensor. */
    SUNLIGHT,

    /** Air temperature, in °C. */
    TEMPERATURE,

    /** Rain (or snow) over the last quarter of an hour, in mm. */
    RAIN,

    /** Wind speed, in km/h. */
    WIND,
}

/** The weather somewhere right now. A measure the service didn't report is simply absent. */
data class CurrentWeather(
    val readings: Map<WeatherMeasure, Double>,
) {
    operator fun get(measure: WeatherMeasure): Double? = readings[measure]
}
