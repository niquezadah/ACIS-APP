package cl.acis.app.repository

import cl.acis.app.data.remote.Access
import cl.acis.app.data.remote.AccountsApi
import cl.acis.app.data.remote.Credentials

internal class AccountRepository(private val api: AccountsApi) {
    suspend fun login(credentials: Credentials) = api.login(credentials)
    suspend fun register(credentials: Credentials) = api.register(credentials).recovery
    suspend fun recover(credentials: Credentials) = api.recover(credentials).recovery
    suspend fun profile() = api.me()
    suspend fun updateName(name: String) = api.edit(Credentials(name = name))
    suspend fun users() = api.users()
    suspend fun updateAccess(id: String, role: String, scope: String) =
        api.access(id, Access(role, scope))

    suspend fun logout() = api.logout()
}
