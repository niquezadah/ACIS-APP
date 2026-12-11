package cl.acis.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.acis.app.viewmodel.OrderFormViewModel
import cl.acis.app.viewmodel.CatalogState
import cl.acis.app.viewmodel.CatalogViewModel
import cl.acis.app.viewmodel.EquipmentViewModel
import cl.acis.app.viewmodel.ForecastViewModel
import cl.acis.app.viewmodel.OrderListState
import cl.acis.app.ui.components.Choice
import cl.acis.app.ui.components.CatalogSelector
import cl.acis.app.ui.components.CatalogReadError
import cl.acis.app.ui.components.EquipmentPicker
import cl.acis.app.ui.components.WeatherNotice
import cl.acis.app.ui.components.ControlShape
import cl.acis.app.ui.components.Field
import cl.acis.app.ui.components.Info
import cl.acis.app.ui.components.Page
import cl.acis.app.ui.components.OrderPanel

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OrderForm(
    s: OrderListState,
    vm: OrderFormViewModel,
    c: CatalogState,
    catalogVm: CatalogViewModel,
    equipment: EquipmentViewModel,
    forecast: ForecastViewModel,
    onManage: (String) -> Unit,
    done: (Long) -> Unit
) {
    val o by vm.draft.collectAsStateWithLifecycle()
    val form by vm.state.collectAsStateWithLifecycle()
    if (s.role != "Jefatura") {
        Text("Solo Jefatura puede crear órdenes", Modifier.padding(20.dp))
        return
    }
    val sites = c.catalog.sites.filter { it.active }
    val technicians = c.catalog.technicians.filter { it.active }
    val addressSite = o.siteId
    val needsCoordinates =
        addressSite != null && o.address.isNotBlank() && (o.latitude.isBlank() || o.longitude.isBlank())
    val focus = LocalFocusManager.current
    val feedback = remember { BringIntoViewRequester() }
    val locating = needsCoordinates && form.locating
    LaunchedEffect(addressSite, o.address, o.id, o.creationKey) { vm.lookUpSite() }
    Page(
        if (o.id == 0L) "Nueva orden" else "Editar orden",
        "Selecciona un local y un técnico registrados para esta visita."
    ) {
        if (c.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        c.readError?.let { CatalogReadError(it, catalogVm::refresh) }
        OrderPanel {
            Text("Local y equipo", style = MaterialTheme.typography.titleMedium)
            CatalogSelector(
                "Local",
                o.siteId,
                sites.find { it.id == o.siteId }?.name ?: o.site,
                sites.map { it.id to "${it.name} · ${it.address}" },
                form.errors["site"],
                c.loaded && c.readError == null && !c.busy && !s.busy
            ) { id ->
                sites.find { it.id == id }?.let {
                    val changingSite = it.id != o.siteId
                    val changingAddress = changingSite || it.address != o.address
                    vm.change(
                        o.copy(
                            siteId = it.id,
                            site = it.name,
                            address = it.address,
                            siteClient = it.client,
                            equipment = if (changingSite) "" else o.equipment,
                            latitude = if (changingAddress) "" else o.latitude,
                            longitude = if (changingAddress) "" else o.longitude
                        )
                    )
                }
            }
            if (c.loaded && sites.isEmpty()) Text("Registra un local activo para crear una orden.")
            TextButton(onClick = { onManage("sites") }, shape = ControlShape, enabled = !s.busy) {
                Text(
                    "Administrar locales"
                )
            }
            val selectedSite = sites.find { it.id == o.siteId }
            if (selectedSite != null) {
                Info("Dirección", selectedSite.address)
                Info("Cliente o empresa", selectedSite.client)
            }
            EquipmentPicker(
                equipment,
                selectedSite?.id,
                o.equipment,
                form.errors["equipment"],
                !s.busy,
                vm::selectEquipment
            )
        }
        OrderPanel {
            Text("Programación y técnico", style = MaterialTheme.typography.titleMedium)
            Field(
                "Fecha de visita (AAAA-MM-DD)",
                o.scheduled,
                form.errors["scheduled"],
                enabled = !form.saving
            ) { vm.change(o.copy(scheduled = it)) }
            Field(
                "Plazo de atención acordado (horas)",
                o.slaHours.takeIf { it > 0 }?.toString().orEmpty(),
                form.errors["sla"],
                enabled = !form.saving
            ) { vm.change(o.copy(slaHours = it.toIntOrNull() ?: 0)) }
            if (addressSite != null && needsCoordinates) {
                Text(
                    if (locating) "Buscando la ubicación del local…" else "No pudimos ubicar la dirección para consultar el pronóstico.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (!locating && o.address.isNotBlank()) TextButton(onClick = vm::lookUpSite, enabled = !s.busy) {
                    Text("Reintentar ubicación")
                }
            }
            WeatherNotice(o, forecast)
            CatalogSelector(
                "Técnico asignado",
                o.technicianId,
                technicians.find { it.id == o.technicianId }?.name ?: o.technician,
                technicians.map { it.id to "${it.name} · ${it.email}" },
                form.errors["technician"],
                c.loaded && c.readError == null && !c.busy && !s.busy
            ) { id ->
                technicians.find { it.id == id }
                    ?.let { vm.change(o.copy(technicianId = it.id, technician = it.name)) }
            }
            if (c.loaded && technicians.isEmpty()) Text("Registra un técnico activo para crear una orden.")
            TextButton(
                onClick = { onManage("technicians") },
                shape = ControlShape,
                enabled = !s.busy
            ) { Text("Administrar técnicos") }
        }
        OrderPanel {
            Text("Tipo y motivo de la visita", style = MaterialTheme.typography.titleMedium)
            Choice(
                "Prioridad",
                listOf("Normal", "Alta", "Urgente"),
                o.priority,
                enabled = !form.saving
            ) { vm.change(o.copy(priority = it)) }
            Choice(
                "Tipo de mantención",
                listOf("Preventiva", "Correctiva"),
                o.type,
                enabled = !form.saving
            ) { vm.change(o.copy(type = it)) }
            Field(
                "Motivo de la visita",
                o.problem,
                form.errors["problem"],
                multiline = true,
                enabled = !form.saving
            ) { vm.change(o.copy(problem = it)) }
        }
        Button(
            shape = ControlShape,
            onClick = {
                focus.clearFocus()
                vm.saveNew(done)
            },
            enabled = !s.busy && !locating && !c.busy && c.loaded && c.readError == null && sites.isNotEmpty() && technicians.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when {
                    form.saving -> "Guardando orden…"
                    o.id == 0L -> "Crear orden"
                    else -> "Guardar cambios"
                }
            )
        }
        val messages = form.saveError?.let(::listOf) ?: form.errors.values.distinct()
        if (messages.isNotEmpty()) {
            Column(
                Modifier.bringIntoViewRequester(feedback)
                    .semantics { liveRegion = LiveRegionMode.Polite }) {
                messages.forEach {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            LaunchedEffect(messages) {
                withFrameNanos { }
                feedback.bringIntoView()
            }
        }
    }
}
