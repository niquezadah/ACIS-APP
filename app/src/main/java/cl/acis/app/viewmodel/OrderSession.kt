package cl.acis.app.viewmodel

import cl.acis.app.data.OrderRepository
import cl.acis.app.model.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class OrderListState(
    val orders: List<Order> = emptyList(),
    val role: String = "Técnico",
    val busy: Boolean = false,
    val ordersLoaded: Boolean = false,
    val orderReadError: String? = null,
    val unreadableOrderIds: List<Long> = emptyList(),
    val message: String? = null
) {
    val completeOrderList: Boolean
        get() = ordersLoaded && orderReadError == null && unreadableOrderIds.isEmpty()
    val emptyDatabase: Boolean
        get() = completeOrderList && orders.isEmpty()
}

/** Estado de las órdenes que comparten las pantallas de una sesión. */
internal class OrderSession(val repository: OrderRepository, role: String) {
    private val mutable = MutableStateFlow(OrderListState(role = role))
    val state = mutable.asStateFlow()

    fun update(transform: (OrderListState) -> OrderListState) = mutable.update(transform)

    fun showMessage(message: String?) = update { it.copy(message = message) }

    suspend fun whileIdle(action: suspend () -> Unit) {
        if (state.value.busy) return
        update { it.copy(busy = true) }
        try {
            action()
        } finally {
            update { it.copy(busy = false) }
        }
    }

    suspend fun readOrders() {
        try {
            val result = repository.read()
            update {
                it.copy(
                    orders = result.orders, ordersLoaded = true, orderReadError = null,
                    unreadableOrderIds = result.unreadableOrderIds
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            update {
                it.copy(orderReadError = "No se pudieron leer las órdenes. Reintenta la lectura. Si el problema continúa, conserva la instalación y solicita una revisión.")
            }
        }
    }

    suspend fun saveOrder(order: Order): Order {
        val saved = repository.savedSnapshot(order, repository.save(order))
        update { current ->
            val orders = if (current.orders.any { it.id == saved.id }) {
                current.orders.map { if (it.id == saved.id) saved else it }
            } else listOf(saved) + current.orders
            current.copy(orders = orders)
        }
        return saved
    }

    suspend fun saveChanges(order: Order, onSaved: (Order) -> Unit = {}) = whileIdle {
        try {
            val saved = saveOrder(order)
            showMessage("Cambios guardados")
            onSaved(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            showMessage("No se pudo guardar. Tus datos siguen en el formulario; vuelve a intentarlo.")
        }
    }
}
