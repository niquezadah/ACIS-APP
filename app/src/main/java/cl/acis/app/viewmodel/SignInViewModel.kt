package cl.acis.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.acis.app.data.remote.Credentials
import cl.acis.app.data.remote.Session
import cl.acis.app.data.remote.connectionMessage
import cl.acis.app.model.accountError
import cl.acis.app.repository.AccountRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class AccountMode(val label: String) {
    LOGIN("Ingresar"), REGISTER("Registrarme"), RECOVER("Recuperar")
}

internal data class SignInState(
    val mode: AccountMode = AccountMode.LOGIN,
    val email: String = "",
    val password: String = "",
    val name: String = "",
    val recovery: String = "",
    val issued: String = "",
    val error: String = "",
    val busy: Boolean = false
)

internal class SignInViewModel(private val accounts: AccountRepository) : ViewModel() {
    private val mutable = MutableStateFlow(SignInState())
    val state = mutable.asStateFlow()

    fun selectMode(label: String) {
        val mode = AccountMode.entries.first { it.label == label }
        mutable.update { it.copy(mode = mode, error = "") }
    }

    fun setEmail(email: String) = mutable.update { it.copy(email = email) }
    fun setName(name: String) = mutable.update { it.copy(name = name) }
    fun setPassword(password: String) = mutable.update { it.copy(password = password) }
    fun setRecovery(recovery: String) = mutable.update { it.copy(recovery = recovery) }

    fun acknowledgeRecovery() {
        mutable.update { it.copy(mode = AccountMode.LOGIN, issued = "", password = "", recovery = "") }
    }

    fun submit(onLogin: (Session) -> Unit) {
        val input = state.value
        if (input.busy) return
        val error = accountError(input.mode.label, input.email, input.password, input.name, input.recovery)
        mutable.update { it.copy(error = error, busy = error.isEmpty()) }
        if (error.isNotEmpty()) return

        viewModelScope.launch {
            try {
                val credentials = Credentials(
                    input.email.trim(), input.password, input.name.trim(), input.recovery.trim()
                )
                when (input.mode) {
                    AccountMode.LOGIN -> {
                        val session = accounts.login(credentials)
                        mutable.value = SignInState()
                        onLogin(session)
                    }
                    AccountMode.REGISTER -> {
                        val recovery = accounts.register(credentials)
                        mutable.update { it.copy(issued = recovery) }
                    }
                    AccountMode.RECOVER -> {
                        val recovery = accounts.recover(credentials)
                        mutable.update { it.copy(issued = recovery) }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutable.update { it.copy(error = connectionMessage(error)) }
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }
}
