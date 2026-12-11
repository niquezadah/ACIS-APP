package cl.acis.app.repository

import cl.acis.app.data.local.CachedVisit
import cl.acis.app.data.local.FieldDatabase
import cl.acis.app.data.local.FieldPhotoFiles
import cl.acis.app.data.remote.FieldApi
import cl.acis.app.data.remote.Visit
import cl.acis.app.data.remote.toRemoteOrder
import com.google.gson.Gson
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.HttpException

class SyncConflict(val orderId: Long) : Exception("La orden cambió en el servidor")

// FieldStore coordina el acceso desde la app y WorkManager con el mismo bloqueo por cuenta.
internal class FieldSync(
    private val api: FieldApi,
    private val database: FieldDatabase,
    private val photos: FieldPhotoFiles,
    private val technician: Boolean
) {
    suspend fun sync() {
        val conflicts = mutableSetOf<Long>()
        while (true) {
            val (sequence, orderId, request) = database.nextPending(conflicts) ?: break
            try {
                if (technician) {
                    request.photos.forEach { digest ->
                        api.upload(orderId, digest, photos.file(digest).asRequestBody("application/octet-stream".toMediaType()))
                    }
                }
                api.update(orderId, request)
                database.acknowledge(sequence)
            } catch (e: HttpException) {
                if (e.code() !in listOf(400, 403, 404, 409)) throw e
                conflicts.add(orderId)
            }
        }

        val remote = api.orders()
        remote.filterNot { it.order.id in conflicts }.forEach { cache(it) }
        database.removeMissingVisits(remote.map { it.order.id }.toSet() + conflicts)
        photos.discardUnused(database.referencedPhotos())
        conflicts.firstOrNull()?.let { throw SyncConflict(it) }
    }

    suspend fun cache(visit: Visit) = database.storeVisit(localVisit(visit))

    private suspend fun localVisit(visit: Visit): CachedVisit {
        val id = visit.order.id
        val paths = visit.photos.map { digest ->
            photos.cache(digest) { output ->
                api.download(id, digest).use { body -> body.byteStream().copyTo(output) }
            }.absolutePath
        }
        val plan = visit.plan
        val order = visit.order.toRemoteOrder(id).order.copy(
            siteId = plan.site,
            technicianId = plan.technician,
            scheduled = plan.scheduled,
            latitude = plan.latitude?.toString().orEmpty(),
            longitude = plan.longitude?.toString().orEmpty(),
            slaHours = plan.slaHours,
            created = visit.created,
            serverRevision = visit.revision,
            correctionReason = visit.correctionReason
        ).withPhotos(paths)
        return CachedVisit(order, requireNotNull(visit.order.clientOrderId))
    }

    suspend fun exportAndResolve(id: Long, openBackup: () -> OutputStream) {
        val saved = database.orderJson(id)
        val changes = database.pendingFor(id)
        check(changes.isNotEmpty())
        val remote = api.orders().firstOrNull { it.order.id == id }

        ZipOutputStream(openBackup()).use { zip ->
            zip.putNextEntry(ZipEntry("orden.json"))
            zip.write(saved.toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("cambios.json"))
            zip.write(Gson().toJson(changes).toByteArray())
            zip.closeEntry()
            changes.flatMap { it.photos }.distinct().forEach { digest ->
                zip.putNextEntry(ZipEntry("fotos/$digest"))
                photos.file(digest).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }

        database.resolve(id, remote?.let { localVisit(it) })
    }
}
