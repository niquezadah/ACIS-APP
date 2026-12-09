package cl.acis.app.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import cl.acis.app.data.local.SessionStorage
import cl.acis.app.data.remote.Profile
import cl.acis.app.data.remote.Session
import cl.acis.app.repository.FieldSynchronization
import cl.acis.app.repository.SyncConflict
import java.io.IOException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.HttpException
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
class SessionViewModelTest {
    private val account = Session(
        "test", Long.MAX_VALUE, Profile("tech", "tech@example.invalid", "Técnico", "Técnico", "1")
    )

    private class FakeSynchronization(override val session: Session) : FieldSynchronization {
        var failure: Exception? = null
        var failBackup = false
        var attempts = 0
        var restored: Long? = null
        override suspend fun sync() {
            attempts++
            failure?.let { throw it }
        }
        override suspend fun pending() = 2
        override suspend fun exportAndResolve(id: Long, uri: Uri) {
            if (failBackup) throw IOException()
            restored = id
        }
    }

    private fun onMain(test: (SessionViewModel, SessionStorage) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val storage = SessionStorage(instrumentation.targetContext)
        storage.save(null)
        val views = ViewModelStore()
        try {
            instrumentation.runOnMainSync {
                val vm = SessionViewModel(storage)
                views.put("session", vm)
                test(vm, storage)
            }
        } finally {
            instrumentation.runOnMainSync { views.clear() }
            storage.save(null)
        }
    }

    @Test fun sessionPersistsAndOnlyItsOwnStoreCanSynchronize() = onMain { vm, storage ->
        val store = FakeSynchronization(account)
        vm.watch(store)
        assertEquals(0, store.attempts)
        vm.change(account)
        assertEquals(account, storage.load())
        vm.watch(store)
        vm.watch(store)
        assertEquals(1, store.attempts)
        assertEquals("Al día con el servidor", vm.syncState.value.status)
        assertEquals(1L, vm.syncState.value.revision)
        vm.change(null)
        assertNull(storage.load())
        assertNull(vm.session.value)
    }

    @Test fun conflictStaysPendingAfterFailedBackupAndRefreshesOrdersAfterRecovery() = onMain { vm, _ ->
        val store = FakeSynchronization(account).apply { failure = SyncConflict(42) }
        val destination = Uri.parse("content://acis.test/backup")
        vm.change(account)
        vm.watch(store)
        assertEquals(42L, vm.syncState.value.conflict)
        assertTrue(vm.syncState.value.status.endsWith("Cambios pendientes: 2"))

        store.failBackup = true
        var message = ""
        vm.resolve(42, destination) { message = it }
        assertTrue(message.contains("siguen en el teléfono"))
        assertEquals(42L, vm.syncState.value.conflict)
        assertFalse(vm.syncState.value.resolving)

        store.failBackup = false
        vm.resolve(42, destination) { message = it }
        assertEquals(42L, store.restored)
        assertNull(vm.syncState.value.conflict)
        assertEquals(1L, vm.syncState.value.revision)
        assertEquals("Copia guardada y orden actualizada", message)
    }

    @Test fun lossOfConnectivityKeepsTheSessionButUnauthorizedClearsIt() = onMain { vm, storage ->
        vm.change(account)
        vm.watch(FakeSynchronization(account).apply { failure = IOException() })
        assertEquals(account, vm.session.value)
        assertTrue(vm.syncState.value.status.startsWith("Sin conexión"))
        vm.watch(FakeSynchronization(account).apply {
            failure = HttpException(Response.error<Unit>(401, "".toResponseBody()))
        })
        assertNull(vm.session.value)
        assertNull(storage.load())
    }
}
