package cl.acis.app.repository

import cl.acis.app.data.remote.Equipment
import cl.acis.app.data.remote.FieldApi
import java.util.UUID

internal interface EquipmentRepository {
    suspend fun read(siteId: String): List<Equipment>
    suspend fun create(siteId: String, name: String, location: String): Equipment
}

internal class RemoteEquipmentRepository(private val api: FieldApi) : EquipmentRepository {
    override suspend fun read(siteId: String) = api.equipment(siteId)

    override suspend fun create(siteId: String, name: String, location: String): Equipment {
        val equipment = Equipment(UUID.randomUUID().toString(), siteId, name, location, true, 0)
        api.saveEquipment(equipment.id, equipment)
        return equipment
    }
}
