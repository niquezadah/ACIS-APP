package cl.acis.app.viewmodel

import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import cl.acis.app.data.CatalogRepository
import cl.acis.app.data.remote.Access
import cl.acis.app.data.remote.AccountsApi
import cl.acis.app.data.remote.Credentials
import cl.acis.app.data.remote.Profile
import cl.acis.app.data.remote.Recovery
import cl.acis.app.data.remote.Session
import cl.acis.app.model.Catalog
import cl.acis.app.model.Site
import cl.acis.app.model.Technician
import cl.acis.app.repository.AccountRepository
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountViewModelsTest {
    private val admin = Profile("admin", "admin@example.invalid", "Admin", "Administrador", "")
    private val client = Profile("client", "cliente@example.invalid", "Cliente", "Cliente", "old")
    private val catalogs = object : CatalogRepository {
        override suspend fun read() = Catalog(
            technicians = listOf(Technician("tech", "Técnica", "tecnica@example.invalid")),
            sites = listOf(Site(id = "site", name = "Centro"), Site(id = "old", name = "Antiguo", active = false))
        )
        override suspend fun saveTechnician(value: Technician) = error("Solo lectura en esta prueba")
        override suspend fun saveSite(value: Site) = error("Solo lectura en esta prueba")
    }

    private fun onMain(test: (ViewModelStore) -> Unit) {
        val views = ViewModelStore()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        try {
            instrumentation.runOnMainSync { test(views) }
        } finally {
            instrumentation.runOnMainSync { views.clear() }
        }
    }

    private inner class FakeAccounts : AccountsApi {
        var lastCredentials: Credentials? = null
        var lastAccess: Pair<String, Access>? = null
        var updatedName: String? = null
        var loggedOut = false
        var fail = false
        val session = Session("test", Long.MAX_VALUE, admin)

        override suspend fun login(c: Credentials): Session {
            lastCredentials = c
            if (fail) throw IOException()
            return session
        }
        override suspend fun register(c: Credentials): Recovery {
            lastCredentials = c
            return Recovery("clave-registro")
        }
        override suspend fun recover(c: Credentials): Recovery {
            lastCredentials = c
            return Recovery("clave-nueva")
        }
        override suspend fun me() = admin
        override suspend fun edit(c: Credentials): Profile {
            if (fail) throw IOException()
            updatedName = c.name
            return admin.copy(name = c.name)
        }
        override suspend fun logout() { loggedOut = true }
        override suspend fun users() = listOf(admin, client)
        override suspend fun access(id: String, a: Access) { lastAccess = id to a }
    }

    @Test fun loginValidatesAndKeepsFormOnFailureBeforeClearingItOnSuccess() = onMain { views ->
        val api = FakeAccounts()
        val vm = SignInViewModel(AccountRepository(api))
        views.put("login", vm)

        vm.submit { fail("Correo inválido") }
        assertNull(api.lastCredentials)
        assertEquals("Ingresa un correo válido.", vm.state.value.error)
        vm.setEmail("  admin@example.invalid ")
        vm.setPassword("clave-prueba")
        api.fail = true
        vm.submit { fail("El servicio falló") }
        assertEquals("admin@example.invalid", api.lastCredentials?.email)
        assertEquals("clave-prueba", vm.state.value.password)
        assertTrue(vm.state.value.error.isNotEmpty())
        assertFalse(vm.state.value.busy)

        api.fail = false
        var result: Session? = null
        vm.submit { result = it }
        assertEquals(api.session, result)
        assertEquals(SignInState(), vm.state.value)
    }

    @Test fun registerAndRecoverShowTheIssuedKeyAndClearSensitiveFieldsAfterAcknowledgement() = onMain { views ->
        val api = FakeAccounts()
        val vm = SignInViewModel(AccountRepository(api))
        views.put("login", vm)
        vm.selectMode("Registrarme")
        vm.setEmail(client.email)
        vm.setName("  Cliente Prueba  ")
        vm.setPassword("clave-prueba")
        vm.submit { fail("El registro no inicia sesión") }
        assertEquals("Cliente Prueba", api.lastCredentials?.name)
        assertEquals("clave-registro", vm.state.value.issued)
        vm.acknowledgeRecovery()
        vm.selectMode("Recuperar")
        vm.setRecovery("  clave-registro ")
        vm.setPassword("otra-clave")
        vm.submit { fail("Recuperar no inicia sesión") }
        assertEquals("clave-registro", api.lastCredentials?.recovery)
        assertEquals("clave-nueva", vm.state.value.issued)
        vm.acknowledgeRecovery()
        assertEquals(AccountMode.LOGIN, vm.state.value.mode)
        assertEquals("", vm.state.value.password)
        assertEquals("", vm.state.value.recovery)
    }

    @Test fun profileSavesNameAndOnlyGrantsLinkedRolesWithASelection() = onMain { views ->
        val api = FakeAccounts()
        val vm = ProfileViewModel(admin, AccountRepository(api), catalogs, manageUsers = true)
        views.put("profile", vm)
        assertEquals(listOf(client), vm.state.value.eligibleUsers)
        vm.selectUser(admin.id)
        assertNull(vm.state.value.selected)
        vm.selectUser(client.id)
        assertEquals("Antiguo", vm.state.value.linkName)
        assertEquals(listOf("site" to "Centro"), vm.state.value.linkOptions)
        vm.selectRole("Técnico")
        vm.saveAccess()
        assertNull(api.lastAccess)
        vm.selectLink("tech")
        vm.saveAccess()
        assertEquals(client.id to Access("Técnico", "tech"), api.lastAccess)
        assertNull(vm.state.value.selected)

        vm.setName(" ")
        vm.saveName()
        assertNull(api.updatedName)
        vm.setName("  Nombre nuevo ")
        api.fail = true
        vm.saveName()
        assertTrue(vm.state.value.message.contains("conectar"))
        api.fail = false
        vm.saveName()
        assertEquals("Nombre nuevo", api.updatedName)
        var exited = false
        vm.logout { exited = true }
        assertTrue(api.loggedOut && exited)
    }
}
