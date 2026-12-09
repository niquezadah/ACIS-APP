package cl.acis.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.acis.app.data.CatalogRepository
import cl.acis.app.model.CatalogRules
import cl.acis.app.model.Order
import cl.acis.app.model.Rules
import cl.acis.app.model.Stage
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

internal data class OrderFormState(
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false,
    val saveError: String? = null
)

internal class OrderFormViewModel(
    private val session: OrderSession,
    private val catalogRepository: CatalogRepository,
    private val savedState: SavedStateHandle
) : ViewModel() {
    val draft = savedState.getStateFlow("draft", Order())
    private val mutable = MutableStateFlow(OrderFormState())
    val state = mutable.asStateFlow()

    fun change(order: Order) {
        savedState["draft"] = order
        mutable.update { it.copy(errors = emptyMap(), saveError = null) }
    }

    fun selectEquipment(siteId: String, name: String) {
        val order = draft.value
        if (order.siteId != siteId) return
        savedState["draft"] = order.copy(equipment = name)
        mutable.update { it.copy(errors = it.errors - "equipment", saveError = null) }
    }

    fun locateDraftSite(siteId: String, address: String, latitude: Double, longitude: Double) {
        val order = draft.value
        if (order.siteId != siteId || order.address != address) return
        savedState["draft"] = order.copy(latitude = latitude.toString(), longitude = longitude.toString())
    }

    fun saveNew(onSaved: (Long) -> Unit) {
        val current = session.state.value
        if (current.role != "Jefatura") {
            session.showMessage("Solo Jefatura puede crear una orden.")
            return
        }
        if (current.busy) return
        val order = draft.value
        if (order.stage != Stage.ASSIGNED ||
            order.id != 0L && current.orders.none { it.id == order.id && it.stage == Stage.ASSIGNED }
        ) {
            mutable.update { it.copy(saveError = "Esta orden ya no se puede editar. Vuelve al listado y actualízalo.") }
            return
        }
        viewModelScope.launch {
            session.whileIdle {
                mutable.value = OrderFormState(saving = true)
                try {
                    val catalog = catalogRepository.read()
                    val selection = CatalogRules.selection(order, catalog)
                    if (selection.isNotEmpty()) {
                        mutable.update { it.copy(errors = selection) }
                        return@whileIdle
                    }
                    val validated = CatalogRules.snapshot(order, catalog)
                    val errors = Rules.creation(validated)
                    if (errors.isNotEmpty()) {
                        mutable.update { it.copy(errors = errors) }
                        return@whileIdle
                    }
                    val saved = session.saveOrder(validated)
                    change(saved)
                    session.showMessage("Cambios guardados")
                    onSaved(saved.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutable.update { it.copy(saveError = saveMessage(e)) }
                } finally {
                    mutable.update { it.copy(saving = false) }
                }
            }
        }
    }

    private fun saveMessage(error: Exception): String = when (error) {
        is HttpException -> when (error.code()) {
            400 -> "El servidor rechazó los datos. Confirma el equipo del local y revisa la fecha y el plazo de atención."
            401 -> "Tu sesión ya no es válida. Vuelve a iniciar sesión."
            403 -> "Tu cuenta ya no tiene permiso para guardar esta orden."
            404, 409 -> "La orden o sus registros cambiaron. Revisa la selección y vuelve a intentarlo."
            else -> "El servidor no pudo confirmar el guardado. Vuelve a intentarlo desde este formulario."
        }
        is IOException -> "No se pudo confirmar el guardado. Revisa tu conexión y reintenta desde este formulario."
        else -> "No pudimos confirmar el guardado. Vuelve a intentarlo desde este formulario."
    }
}
