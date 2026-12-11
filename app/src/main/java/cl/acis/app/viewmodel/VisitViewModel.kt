package cl.acis.app.viewmodel

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.acis.app.data.local.EvidenceStore
import cl.acis.app.data.local.VisitLocation
import cl.acis.app.model.Order
import cl.acis.app.model.Rules
import cl.acis.app.model.Stage
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal class VisitViewModel(
    private val session: OrderSession,
    private val evidenceStore: EvidenceStore,
    private val savedState: SavedStateHandle,
    private val readLocation: suspend () -> VisitLocation = { VisitLocation.Disabled }
) : ViewModel() {
    val draft = savedState.getStateFlow("draft", Order())
    private val validation = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors = validation.asStateFlow()
    private val locating = MutableStateFlow(false)
    val locationInProgress = locating.asStateFlow()
    private var locationRequest: Job? = null
    private var locationAttempt = 0
    private var draftSession = 0
    private var leaving = false

    fun open(order: Order) {
        cancelLocation()
        draftSession++
        change(order)
    }

    fun change(order: Order) {
        savedState["draft"] = order
        validation.value = emptyMap()
    }

    fun notify(message: String) = session.showMessage(message)

    fun locate() {
        if (locating.value) return
        val generation = draftSession
        val attempt = ++locationAttempt
        locating.value = true
        locationRequest = viewModelScope.launch {
            try {
                val result = readLocation()
                if (generation != draftSession) return@launch
                when (result) {
                    is VisitLocation.Found -> change(
                        draft.value.copy(location = String.format(
                            Locale.US, "%.5f, %.5f · ±%.0f m",
                            result.latitude, result.longitude, result.accuracy
                        ))
                    )
                    VisitLocation.Disabled -> notify("Activa la ubicación del teléfono y vuelve a intentarlo.")
                    VisitLocation.TimedOut -> notify("No fue posible obtener la ubicación. Puedes guardar y reintentar después.")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                notify("No se pudo acceder a la ubicación.")
            } finally {
                if (locationAttempt == attempt) locating.value = false
            }
        }
    }

    fun cancelLocation() {
        locationAttempt++
        locationRequest?.cancel()
        locating.value = false
    }

    fun prepareCapture() = evidenceStore.prepareCapture(draft.value.id)

    fun discardCapture(path: String) {
        if (path.isBlank()) return
        viewModelScope.launch { evidenceStore.discard(listOf(path)) }
    }

    fun addPhoto(path: String) {
        val order = draft.value
        if (order.evidencePhotos.size >= Rules.MAX_PHOTOS) {
            notify("Puedes agregar hasta 10 fotografías por orden")
            return
        }
        change(order.withPhotos(order.evidencePhotos + path))
    }

    fun removePhoto(path: String) {
        if (session.state.value.busy) return
        val order = draft.value
        change(order.withPhotos(order.evidencePhotos.filterNot { it == path }))
    }

    fun importPhotos(uris: List<Uri>) {
        if (uris.isEmpty() || session.state.value.busy) return
        val available = Rules.MAX_PHOTOS - draft.value.evidencePhotos.size
        if (available <= 0) {
            notify("Ya agregaste las 10 fotografías permitidas")
            return
        }
        val distinct = uris.distinct()
        val selected = distinct.take(available)
        val generation = draftSession
        viewModelScope.launch {
            session.whileIdle {
                try {
                    val imported = evidenceStore.importPhotos(selected)
                    if (generation != draftSession) {
                        evidenceStore.discard(imported)
                        return@whileIdle
                    }
                    val order = draft.value
                    change(order.withPhotos(order.evidencePhotos + imported))
                    notify(when {
                        imported.size < selected.size -> "Se agregaron ${imported.size} fotos. Algunas no se pudieron abrir."
                        distinct.size > available -> "Se agregaron ${imported.size} fotos para completar el máximo de 10."
                        else -> "${imported.size} fotografías agregadas"
                    })
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    notify("No se pudieron importar las fotografías. Vuelve a intentarlo.")
                }
            }
        }
    }

    fun saveVisitBeforeLeaving(orderId: Long, onSaved: () -> Unit) {
        if (leaving) return
        leaving = true
        val generation = draftSession
        viewModelScope.launch {
            try {
                session.state.first { !it.busy }
                val order = draft.value
                val stored = session.state.value.orders.find { it.id == orderId }
                if (generation != draftSession || order.id != orderId || order.stage != Stage.ACTIVE || stored?.stage != Stage.ACTIVE) {
                    notify("No se pudo identificar el avance de esta visita.")
                    return@launch
                }
                if (stored == order) {
                    onSaved()
                    return@launch
                }
                validation.value = Rules.photoLimit(order)
                if (validation.value.isNotEmpty()) return@launch

                session.whileIdle {
                    session.repository.save(order)
                    session.readOrders()
                    notify("Avance guardado automáticamente")
                    onSaved()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notify("No se pudo guardar el avance. Tus datos siguen aquí; vuelve a intentarlo.")
            } finally {
                leaving = false
            }
        }
    }

    fun saveDraft(onSaved: () -> Unit) {
        val order = draft.value
        if (!isActive(order)) return
        validation.value = Rules.photoLimit(order)
        if (validation.value.isEmpty()) save(order, onSaved)
    }

    fun finish(onSaved: () -> Unit) {
        val order = draft.value
        val current = session.state.value
        if (current.busy) return
        if (current.role != "Técnico" || !isActive(order)) {
            notify("Esta acción no corresponde al estado actual.")
            return
        }
        validation.value = Rules.closing(order)
        if (validation.value.isEmpty()) {
            val departure = if (order.correctionReason == null) System.currentTimeMillis() else order.departure
            save(order.copy(stage = Stage.DONE, departure = departure, correctionReason = null), onSaved)
        }
    }

    private fun isActive(order: Order): Boolean =
        order.stage == Stage.ACTIVE && session.state.value.orders.any { it.id == order.id && it.stage == Stage.ACTIVE }

    private fun save(order: Order, onSaved: () -> Unit) {
        viewModelScope.launch {
            session.saveChanges(order) { saved ->
                change(saved)
                onSaved()
            }
        }
    }
}
