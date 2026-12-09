package cl.acis.app.ui.account

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.acis.app.data.remote.Session
import cl.acis.app.ui.components.Choice
import cl.acis.app.ui.components.ControlShape
import cl.acis.app.ui.components.Field
import cl.acis.app.ui.components.Page
import cl.acis.app.viewmodel.AccountMode
import cl.acis.app.viewmodel.SignInViewModel

@Composable
internal fun SignInScreen(vm: SignInViewModel, onLogin: (Session) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    Page("ACIS en Terreno", "Accede con el correo de tu cuenta.") {
        if (state.issued.isNotEmpty()) {
            Text("Guarda esta clave de recuperación. La necesitarás si olvidas tu contraseña.")
            SelectionContainer { Text(state.issued) }
            Button(onClick = vm::acknowledgeRecovery) { Text("Ya guardé mi clave") }
        } else {
            Choice("Cuenta", AccountMode.entries.map { it.label }, state.mode.label, enabled = !state.busy, onChange = vm::selectMode)
            Field("Correo", state.email, enabled = !state.busy, onChange = vm::setEmail)
            if (state.mode == AccountMode.REGISTER) {
                Field("Nombre", state.name, enabled = !state.busy, onChange = vm::setName)
            }
            if (state.mode == AccountMode.RECOVER) {
                Field("Clave de recuperación", state.recovery, enabled = !state.busy, onChange = vm::setRecovery)
            }
            OutlinedTextField(
                state.password,
                vm::setPassword,
                Modifier.fillMaxWidth(),
                enabled = !state.busy,
                singleLine = true,
                label = { Text(if (state.mode == AccountMode.RECOVER) "Nueva contraseña" else "Contraseña") },
                shape = ControlShape,
                visualTransformation = PasswordVisualTransformation()
            )
            if (state.mode != AccountMode.LOGIN) Text("Usa al menos 10 caracteres.")
            if (state.error.isNotBlank()) Text(state.error, color = MaterialTheme.colorScheme.error)
            Button(
                enabled = !state.busy,
                onClick = { vm.submit(onLogin) },
                shape = ControlShape
            ) { Text(if (state.busy) "Un momento…" else state.mode.label) }
        }
    }
}
