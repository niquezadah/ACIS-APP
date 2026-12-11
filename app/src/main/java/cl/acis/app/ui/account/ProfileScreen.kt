package cl.acis.app.ui.account

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.acis.app.ui.components.CatalogSelector
import cl.acis.app.ui.components.Choice
import cl.acis.app.ui.components.ControlShape
import cl.acis.app.ui.components.Field
import cl.acis.app.ui.components.OrderPanel
import cl.acis.app.ui.components.Page
import cl.acis.app.viewmodel.ProfileViewModel

@Composable
internal fun ProfileScreen(vm: ProfileViewModel, onExit: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val profile = state.profile
    Page("Mi cuenta", "${profile.email} · ${profile.role}") {
        OrderPanel {
            Field("Nombre", state.name, enabled = !state.busy, onChange = vm::setName)
            Button(onClick = vm::saveName, enabled = state.canSaveName, shape = ControlShape) {
                Text("Guardar nombre")
            }
        }
        if (state.message.isNotBlank()) Text(state.message)
        OutlinedButton(onClick = { vm.logout(onExit) }, enabled = !state.busy, shape = ControlShape) {
            Text("Cerrar sesión")
        }
    }
}

@Composable
internal fun UsersScreen(vm: ProfileViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    Page("Usuarios", "Cuentas y permisos") {
        OrderPanel {
            if (state.busy) androidx.compose.material3.LinearProgressIndicator()
            CatalogSelector(
                "Cuenta",
                state.selected?.id,
                state.selected?.email.orEmpty(),
                state.eligibleUsers.map { it.id to it.email },
                null,
                !state.busy,
                select = vm::selectUser
            )
            state.selected?.let { user ->
                Text("Perfil actual · ${user.role}", style = MaterialTheme.typography.bodyMedium)
                Choice(
                    "Nuevo perfil",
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
            OutlinedButton(onClick = vm::refresh, enabled = !state.busy, shape = ControlShape) {
                Text("Actualizar registros")
            }
        }
        if (state.message.isNotBlank()) Text(state.message)
    }
}
