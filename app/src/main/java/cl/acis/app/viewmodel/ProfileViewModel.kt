package cl.acis.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.acis.app.data.CatalogRepository
import cl.acis.app.data.remote.Profile
import cl.acis.app.data.remote.connectionMessage
import cl.acis.app.model.Catalog
import cl.acis.app.repository.AccountRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ProfileState(
    val profile: Profile,
    val name: String = profile.name,
    val message: String = "",
    val users: List<Profile> = emptyList(),
    val catalog: Catalog = Catalog(),
    val selected: Profile? = null,
    val role: String = "Cliente",
    val link: String = "",
    val busy: Boolean = false
) {
    val admin: Boolean get() = profile.role == "Administrador"
    val canSaveName: Boolean get() = !busy && name.trim().length in 2..120
    val eligibleUsers: List<Profile> get() = users.filter { it.id != profile.id }
    val needsLink: Boolean get() = role == "Cliente" || role == "Técnico"
    val canSaveAccess: Boolean get() = admin && selected != null && !busy && (!needsLink || link.isNotBlank())
    val linkName: String
        get() = when (role) {
            "Cliente" -> catalog.sites.firstOrNull { it.id == link }?.name.orEmpty()
            "Técnico" -> catalog.technicians.firstOrNull { it.id == link }?.name.orEmpty()
            else -> ""
        }
    val linkOptions: List<Pair<String, String>>
        get() = when (role) {
            "Cliente" -> catalog.sites.filter { it.active }.map { it.id to it.name }
            "Técnico" -> catalog.technicians.filter { it.active }.map { it.id to it.name }
            else -> emptyList()
        }
}

internal class ProfileViewModel(
    profile: Profile,
    private val accounts: AccountRepository,
    private val catalogs: CatalogRepository,
    private val manageUsers: Boolean = false
) : ViewModel() {
    private val mutable = MutableStateFlow(ProfileState(profile))
    val state = mutable.asStateFlow()

    init { refresh() }

    fun refresh() = request {
        val profile = accounts.profile()
        mutable.update { it.copy(name = profile.name) }
        if (manageUsers && state.value.admin) {
            val users = accounts.users()
            mutable.update { it.copy(users = users) }
            val catalog = catalogs.read()
            mutable.update { it.copy(catalog = catalog) }
        }
    }

    fun setName(name: String) = mutable.update { it.copy(name = name) }
    fun selectUser(id: String) {
        val user = state.value.eligibleUsers.firstOrNull { it.id == id } ?: return
        mutable.update { it.copy(selected = user, role = user.role, link = user.scope) }
    }

    fun selectRole(role: String) = mutable.update {
        if (it.role == role) it else it.copy(role = role, link = it.selected?.takeIf { user -> user.role == role }?.scope.orEmpty())
    }
    fun selectLink(id: String) = mutable.update { it.copy(link = id) }

    fun saveName() {
        val input = state.value
        if (!input.canSaveName) return
        request {
            accounts.updateName(input.name.trim())
            mutable.update { it.copy(message = "Nombre actualizado") }
        }
    }

    fun saveAccess() {
        val input = state.value
        val user = input.selected ?: return
        if (!input.canSaveAccess) return
        request {
            accounts.updateAccess(user.id, input.role, input.link)
            val users = accounts.users()
            mutable.update { it.copy(users = users, selected = null, message = "Permisos guardados. La persona debe volver a iniciar sesión.") }
        }
    }

    fun logout(onExit: () -> Unit) = request {
        accounts.logout()
        onExit()
    }

    private fun request(action: suspend () -> Unit) {
        if (state.value.busy) return
        mutable.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutable.update { it.copy(message = connectionMessage(error)) }
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }
}
