package cl.acis.app.data

import cl.acis.app.model.Order

interface OrderRepository {
    suspend fun savedSnapshot(order:Order,id:Long):Order=order.copy(id=id)
    suspend fun all(): List<Order>
    suspend fun read(): OrderReadResult = OrderReadResult(all())
    suspend fun save(order: Order): Long
    suspend fun returnForCorrection(order: Order, reason: String): Order =
        throw UnsupportedOperationException("Este repositorio no admite devoluciones")
    suspend fun delete(id: Long)
}
