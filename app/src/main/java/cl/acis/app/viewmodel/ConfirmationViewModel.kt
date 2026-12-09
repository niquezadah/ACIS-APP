package cl.acis.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.acis.app.model.Order
import cl.acis.app.model.Rules
import cl.acis.app.model.Stage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class ConfirmationViewModel(
    private val session: OrderSession,
    private val savedState: SavedStateHandle
) : ViewModel() {
    val draft = savedState.getStateFlow("draft", Order())
    private val validation = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors = validation.asStateFlow()

    fun change(order: Order) {
        savedState["draft"] = order
        validation.value = emptyMap()
    }

    fun registerConfirmation(id: Long, accepted: Boolean, onSaved: () -> Unit) {
        val current = session.state.value
        if (current.busy) return
        if (current.role != "Cliente") {
            session.showMessage("Solo Cliente puede registrar la conformidad.")
            return
        }
        val order = current.orders.find { it.id == id }
        val edited = draft.value
        if (order == null || order.stage != Stage.DONE || order.customerConfirmed || edited.id != id) {
            session.showMessage("La orden no está pendiente de conformidad.")
            return
        }
        val confirmed = order.copy(customer = edited.customer.trim(), feedback = edited.feedback, customerConfirmed = true)
        validation.value = Rules.confirmation(confirmed, accepted) + Rules.photoLimit(confirmed)
        if (validation.value.isNotEmpty()) return
        viewModelScope.launch {
            session.saveChanges(confirmed) { saved ->
                change(saved)
                onSaved()
            }
        }
    }
}
