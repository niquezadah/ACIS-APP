package cl.acis.app.data

import cl.acis.app.model.Order

data class OrderReadResult(
    val orders: List<Order>,
    val unreadableOrderIds: List<Long> = emptyList()
)
