package cl.acis.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.acis.app.model.forecastText
import cl.acis.app.repository.ForecastRepository
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class ForecastViewModel(private val repository: ForecastRepository) : ViewModel() {
    private data class Request(val latitude: Double, val longitude: Double, val date: LocalDate)

    private val message = MutableStateFlow("")
    val state = message.asStateFlow()
    private var current: Request? = null
    private var job: Job? = null

    fun load(latitude: String, longitude: String, scheduled: String) {
        val lat = latitude.toDoubleOrNull()
        val lon = longitude.toDoubleOrNull()
        val date = runCatching { LocalDate.parse(scheduled) }.getOrNull()
        val request = if (lat != null && lon != null && date != null &&
            lat in -90.0..90.0 && lon in -180.0..180.0
        ) Request(lat, lon, date) else null
        if (request == current) return

        current = request
        job?.cancel()
        message.value = ""
        if (request == null) return
        val today = LocalDate.now()
        if (request.date.isBefore(today) || request.date.isAfter(today.plusDays(15))) {
            message.value = "Pronóstico disponible para los próximos 16 días."
            return
        }
        job = viewModelScope.launch {
            delay(600)
            message.value = try {
                val (rain, wind) = repository.read(request.latitude, request.longitude, request.date)
                forecastText(rain, wind)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                "Pronóstico no disponible."
            }
        }
    }
}
