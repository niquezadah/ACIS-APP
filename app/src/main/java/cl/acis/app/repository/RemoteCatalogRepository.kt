package cl.acis.app.repository

import cl.acis.app.data.CatalogRepository
import cl.acis.app.data.remote.Entry
import cl.acis.app.data.remote.FieldApi
import cl.acis.app.model.Catalog
import cl.acis.app.model.CatalogConflictException
import cl.acis.app.model.Site
import cl.acis.app.model.Technician
import java.util.UUID
import retrofit2.HttpException

internal class RemoteCatalogRepository(private val api: FieldApi) : CatalogRepository {
    override suspend fun read(): Catalog {
        val rows = api.catalog()
        return Catalog(
            technicians = rows.filter { it.kind == "technicians" }.map { Technician(it.id, it.name, it.email, it.active) },
            sites = rows.filter { it.kind == "sites" }.map { Site(it.id, it.name, it.address, it.client, it.active) }
        )
    }

    override suspend fun saveSite(value: Site) = save(
        Entry(value.id.ifBlank { UUID.randomUUID().toString() }, "sites", value.name, value.address, value.client, active = value.active)
    )

    override suspend fun saveTechnician(value: Technician) = save(
        Entry(value.id.ifBlank { UUID.randomUUID().toString() }, "technicians", value.name, email = value.email, active = value.active)
    )

    private suspend fun save(entry: Entry) {
        try {
            api.entry(entry.id, entry)
        } catch (e: HttpException) {
            if (e.code() == 409) throw CatalogConflictException(if (entry.kind == "sites") "name" else "email")
            throw e
        }
    }
}
