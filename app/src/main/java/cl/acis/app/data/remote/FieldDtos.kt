package cl.acis.app.data.remote

data class Entry(
    val id: String,
    val kind: String,
    val name: String,
    val address: String = "",
    val client: String = "",
    val email: String = "",
    val active: Boolean = true
)

data class Plan(
    val site: String,
    val technician: String,
    val scheduled: String,
    val latitude: Double?,
    val longitude: Double?,
    val slaHours: Int
)

data class Write(
    val operation: String,
    val revision: Long,
    val plan: Plan,
    val order: OrderRequestDto,
    val photos: List<String>
)

data class Correction(val revision: Long, val reason: String)

data class Visit(
    val order: OrderResponseDto,
    val plan: Plan,
    val revision: Long,
    val created: Long,
    val photos: List<String>,
    val correctionReason: String? = null
)

data class Equipment(
    val id: String,
    val site: String,
    val name: String,
    val location: String,
    val active: Boolean,
    val lastService: Long
)

data class Event(val name: String, val action: String, val at: Long, val reason: String? = null)
