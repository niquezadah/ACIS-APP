package cl.acis.app.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.acis.app.data.local.SessionStorage
import cl.acis.app.data.remote.Session
import cl.acis.app.data.remote.connectionMessage
import cl.acis.app.repository.FieldSynchronization
import cl.acis.app.repository.SyncConflict
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

internal data class SyncState(
    val status: String = "Conectando…",
    val conflict: Long? = null,
    val revision: Long = 0,
    val resolving: Boolean = false
)

internal class SessionViewModel(private val storage: SessionStorage) : ViewModel() {
    private val activeSession = MutableStateFlow(storage.load())
    val session = activeSession.asStateFlow()
    private val synchronization = MutableStateFlow(SyncState())
    val syncState = synchronization.asStateFlow()
    private var monitor: Job? = null
    private var resolution: Job? = null
    private var store: FieldSynchronization? = null

    fun change(session: Session?) {
        if (session == activeSession.value) return
        monitor?.cancel()
        resolution?.cancel()
        store = null
        storage.save(session)
        synchronization.value = SyncState()
        activeSession.value = session
    }

    fun watch(field: FieldSynchronization) {
        if (store === field || activeSession.value != field.session) return
        monitor?.cancel()
        store = field
        monitor = viewModelScope.launch {
            while (activeSession.value == field.session) {
                if (field.session.expires <= System.currentTimeMillis()) {
                    change(null)
                    break
                }
                try {
                    field.sync()
                    synchronization.update {
                        it.copy(status = "Al día con el servidor", conflict = null, revision = it.revision + 1)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (error is HttpException && error.code() == 401) {
                        change(null)
                        break
                    }
                    val conflict = (error as? SyncConflict)?.orderId
                    val reason = when {
                        conflict != null -> "Hay dos versiones de la OT $conflict."
                        error is HttpException -> connectionMessage(error)
                        else -> "Sin conexión con el servidor."
                    }
                    val pending = field.pending()
                    synchronization.update {
                        it.copy(status = "$reason Cambios pendientes: $pending", conflict = conflict)
                    }
                }
                delay(12_000)
            }
        }
    }

    fun resolve(id: Long, uri: Uri, notify: (String) -> Unit) {
        val field = store ?: return
        if (synchronization.value.resolving) return
        synchronization.update { it.copy(resolving = true) }
        resolution = viewModelScope.launch {
            try {
                field.exportAndResolve(id, uri)
                synchronization.update {
                    it.copy(conflict = it.conflict.takeUnless { orderId -> orderId == id }, revision = it.revision + 1)
                }
                notify("Copia guardada y orden actualizada")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                notify("No se pudo completar la copia. Tus cambios siguen en el teléfono.")
            } finally {
                synchronization.update { it.copy(resolving = false) }
            }
        }
    }
}
