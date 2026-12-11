package cl.acis.app.repository

import android.content.Context
import android.net.Uri
import cl.acis.app.data.CatalogRepository
import cl.acis.app.data.OrderRepository
import cl.acis.app.data.local.CachedVisit
import cl.acis.app.data.local.FieldDatabase
import cl.acis.app.data.local.FieldPhotoFiles
import cl.acis.app.data.remote.Correction
import cl.acis.app.data.remote.Network
import cl.acis.app.data.remote.Plan
import cl.acis.app.data.remote.Session
import cl.acis.app.data.remote.Write
import cl.acis.app.data.remote.toCreateRequestDto
import cl.acis.app.data.remote.toUpdateRequestDto
import cl.acis.app.model.Order
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class FieldStore(
    private val context: Context,
    override val session: Session,
    network: Network,
    private val schedule: (Context, String) -> Unit
) : OrderRepository, FieldSynchronization {
    private val api = network.field
    private val partition = with(session.profile) { UUID.nameUUIDFromBytes("$id|$role|$scope".toByteArray()).toString() }
    private val database = FieldDatabase(context, partition)
    private val photos = FieldPhotoFiles(context, partition)
    private val technician = session.profile.role == "Técnico"
    private val synchronizer = FieldSync(api, database, photos, technician)
    private val lock = locks.computeIfAbsent(partition) { Mutex() }
    val catalogs: CatalogRepository = RemoteCatalogRepository(api)
    internal val accounts = AccountRepository(network.accounts)
    internal val equipment: EquipmentRepository = RemoteEquipmentRepository(api)

    internal suspend fun history(id: Long) = api.history(id)

    override suspend fun all(): List<Order> = serial { database.orders() }

    override suspend fun savedSnapshot(order: Order, id: Long): Order = serial { database.order(id) }

    override suspend fun pending(): Int = serial { database.pendingCount() }

    override suspend fun save(order: Order): Long = serial {
        val plan = Plan(
            requireNotNull(order.siteId), requireNotNull(order.technicianId), order.scheduled,
            order.latitude.toDoubleOrNull(), order.longitude.toDoubleOrNull(), order.slaHours
        )
        val operation = UUID.randomUUID().toString()
        if (order.id == 0L) {
            val key = order.creationKey.ifBlank { operation }
            val visit = api.create(Write(key, 0, plan, order.toCreateRequestDto(key), emptyList()))
            synchronizer.cache(visit)
            return@serial visit.order.id
        }

        val (revision, key) = database.metadata(order.id)
        check(revision == order.serverRevision) { "La orden cambió. Vuelve a abrirla antes de guardar." }
        val digests = order.evidencePhotos.map(photos::keep)
        val request = Write(operation, revision, plan, order.toUpdateRequestDto(key), digests)
        if (technician) {
            val local = order.withPhotos(digests.map { photos.file(it).absolutePath }).copy(serverRevision = revision + 1)
            database.enqueue(CachedVisit(local, key), request)
            schedule(context, session.profile.id)
        } else {
            synchronizer.cache(api.update(order.id, request))
        }
        order.id
    }

    override suspend fun delete(id: Long) = serial {
        api.delete(id, database.revisionForDeletion(id))
        database.deleteVisit(id)
    }

    override suspend fun returnForCorrection(order: Order, reason: String): Order = serial {
        val visit = api.returnForCorrection(order.id, Correction(order.serverRevision, reason))
        synchronizer.cache(visit)
        database.order(order.id)
    }

    override suspend fun sync() = serial { synchronizer.sync() }

    override suspend fun exportAndResolve(id: Long, uri: Uri) = serial {
        synchronizer.exportAndResolve(id) { checkNotNull(context.contentResolver.openOutputStream(uri)) }
    }

    private suspend fun <T> serial(action: suspend () -> T): T =
        withContext(Dispatchers.IO) { lock.withLock { action() } }

    private companion object {
        val locks = ConcurrentHashMap<String, Mutex>()
    }
}
