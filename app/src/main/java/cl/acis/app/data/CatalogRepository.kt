package cl.acis.app.data

import cl.acis.app.model.Catalog
import cl.acis.app.model.Site
import cl.acis.app.model.Technician

interface CatalogRepository {
    suspend fun read(): Catalog
    suspend fun saveTechnician(value: Technician)
    suspend fun saveSite(value: Site)
}
