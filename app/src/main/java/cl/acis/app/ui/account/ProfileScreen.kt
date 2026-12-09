package cl.acis.app.ui.account

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.acis.app.ui.components.CatalogSelector
import cl.acis.app.ui.components.Choice
import cl.acis.app.ui.components.ControlShape
import cl.acis.app.ui.components.Field
import cl.acis.app.ui.components.Page
import cl.acis.app.viewmodel.ProfileViewModel

@Composable
internal fun ProfileScreen(vm: ProfileViewModel, onExit: () -> Unit, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val profile = state.profile
    Page("Mi cuenta", "${profile.email} · ${profile.role}") {
        Field("Nombre", state.name, onChange = vm::setName)
        Button(onClick = vm::saveName, enabled = state.canSaveName, shape = ControlShape) {
            Text("Guardar nombre")
        }
        if (state.admin) {
            Text("Permisos de usuarios", style = MaterialTheme.typography.titleMedium)
            CatalogSelector(
                "Cuenta",
                state.selected?.id,
                state.selected?.email.orEmpty(),
                state.eligibleUsers.map { it.id to it.email },
                null,
                !state.busy,
                select = vm::selectUser
            )
            if (state.selected != null) {
                Choice(
                    "Perfil",
                    listOf("Cliente", "Técnico", "Jefatura", "Administrador"),
                    state.role,
                    enabled = !state.busy,
                    onChange = vm::selectRole
                )
                if (state.needsLink) {
                    CatalogSelector(
                        if (state.role == "Cliente") "Local" else "Ficha del técnico",
                        state.link.ifBlank { null },
                        state.linkName,
                        state.linkOptions,
                        null,
                        !state.busy,
                        select = vm::selectLink
                    )
                }
                Button(
                    enabled = state.canSaveAccess,
                    onClick = vm::saveAccess,
                    shape = ControlShape
                ) { Text("Guardar permisos") }
            }
            TextButton(onClick = vm::refresh, enabled = !state.busy) { Text("Actualizar registros") }
        }
        if (state.message.isNotBlank()) Text(state.message)
        OutlinedButton(onClick = { vm.logout(onExit) }, enabled = !state.busy) { Text("Cerrar sesión") }
        TextButton(onClick = onBack) { Text("Volver a las órdenes") }
    }
}
