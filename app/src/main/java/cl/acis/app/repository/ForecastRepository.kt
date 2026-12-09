package cl.acis.app.repository

import cl.acis.app.data.remote.Weather
import java.time.LocalDate

internal class ForecastRepository(private val api: Weather) {
    suspend fun read(latitude: Double, longitude: Double, date: LocalDate): Pair<Double, Double> {
        val day = date.toString()
        val daily = api.day(latitude, longitude, day, day).daily
        return requireNotNull(daily.rain_sum.first()) to requireNotNull(daily.wind_speed_10m_max.first())
    }
}
