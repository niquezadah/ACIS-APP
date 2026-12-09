package cl.acis.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.acis.app.data.remote.Event
import cl.acis.app.data.remote.connectionMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class OrderHistoryState(
    val expanded: Boolean = false,
    val events: List<Event> = emptyList(),
    val message: String = ""
)

internal class OrderHistoryViewModel(private val read: suspend (Long) -> List<Event>) : ViewModel() {
    private val mutable = MutableStateFlow(OrderHistoryState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    fun toggle() = mutable.update { it.copy(expanded = !it.expanded) }

    fun refresh(orderId: Long, expanded: Boolean) {
        job?.cancel()
        if (!expanded) return
        job = viewModelScope.launch {
            try {
                val events = read(orderId)
                mutable.update { it.copy(events = events, message = "") }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutable.update { it.copy(message = connectionMessage(error)) }
            }
        }
    }
}
