package cl.acis.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.acis.app.data.local.EvidenceStore
import cl.acis.app.model.Order
import cl.acis.app.model.Rules
import cl.acis.app.model.Stage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import retrofit2.HttpException

internal class OrderDetailViewModel(
    private val session: OrderSession,
    private val evidenceStore: EvidenceStore
) : ViewModel() {
    val state = session.state

    fun deleteOrder(id: Long, onDeleted: () -> Unit) {
        val current = state.value
        if (current.role != "Jefatura") {
            session.showMessage("Solo Jefatura puede eliminar una orden.")
            return
        }
        if (current.busy) return
        val order = current.orders.find { it.id == id } ?: return
        viewModelScope.launch {
            session.whileIdle {
                try {
                    session.repository.delete(id)
                    session.update { it.copy(orders = it.orders.filterNot { order -> order.id == id }) }
                    // Las filas que no se pudieron leer también pueden referenciar estas fotos.
                    if (state.value.completeOrderList) {
                        val referenced = state.value.orders.flatMap { it.evidencePhotos }.toSet()
                        runCatching { evidenceStore.discard(order.evidencePhotos.filterNot { it in referenced }) }
                    }
                    session.showMessage("Orden eliminada")
                    onDeleted()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    session.showMessage("No se pudo eliminar la orden. Vuelve a intentarlo.")
                }
            }
        }
    }

    fun advance(order: Order, to: Stage) {
        val current = state.value
        if (current.busy) return
        if (current.role != "Técnico" || (to != Stage.ACCEPTED && to != Stage.ACTIVE) ||
            current.orders.none { it.id == order.id && it.stage == order.stage } || !Rules.canMove(order.stage, to)
        ) {
            session.showMessage("Esta acción no corresponde al estado actual.")
            return
        }
        val arrival = if (to == Stage.ACTIVE) System.currentTimeMillis() else order.arrival
        save(order.copy(stage = to, arrival = arrival))
    }

    fun approveAndClose(id: Long) {
        val current = state.value
        if (current.busy) return
        if (current.role != "Jefatura") {
            session.showMessage("Solo Jefatura puede aprobar y cerrar la orden.")
            return
        }
        val order = current.orders.find { it.id == id }
        if (order == null || !Rules.canMove(order.stage, Stage.CLOSED) || !order.customerConfirmed) {
            session.showMessage("La orden debe estar por confirmar y tener conformidad registrada.")
            return
        }
        save(order.copy(stage = Stage.CLOSED))
    }

    fun returnForCorrection(order: Order, reason: String, onError: (String) -> Unit, onReturned: () -> Unit) {
        val current = state.value
        val note = reason.trim()
        if (current.busy || current.role != "Jefatura" || order.stage != Stage.DONE) return
        if (note.isBlank() || note.length > 300) return

        viewModelScope.launch {
            session.whileIdle {
                try {
                    val returned = session.repository.returnForCorrection(order, note)
                    session.update { it.copy(orders = it.orders.map { item -> if (item.id == order.id) returned else item }) }
                    session.showMessage("Orden devuelta al técnico")
                    onReturned()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val message = if (e is HttpException && e.code() == 409) {
                        "La orden cambió. Actualiza el listado antes de volver a intentarlo."
                    } else "No se pudo devolver la orden. Revisa la conexión y vuelve a intentarlo."
                    onError(message)
                }
            }
        }
    }

    private fun save(order: Order) {
        val photoError = Rules.photoLimit(order)["photo"]
        if (photoError != null) {
            session.showMessage(photoError)
            return
        }
        viewModelScope.launch { session.saveChanges(order) }
    }
}
