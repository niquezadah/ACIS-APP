package cl.acis.app.viewmodel

import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import cl.acis.app.data.remote.Equipment
import cl.acis.app.repository.EquipmentRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EquipmentViewModelTest {
    private class FakeEquipment : EquipmentRepository {
        val items = mutableListOf(
            Equipment("first", "north", "Evaporador", "Azotea", true, 0),
            Equipment("retired", "north", "Retirado", "Bodega", false, 0),
            Equipment("other", "south", "Compresor", "Bodega", true, 0)
        )
        var pendingRead: CompletableDeferred<Unit>? = null
        var failRead = false
        var failSave = false

        override suspend fun read(siteId: String): List<Equipment> {
            pendingRead?.await()
            if (failRead) throw IOException()
            return items.filter { it.site == siteId }
        }

        override suspend fun create(siteId: String, name: String, location: String): Equipment {
            if (failSave) throw IOException()
            return Equipment("new", siteId, name, location, true, 0).also(items::add)
        }
    }

    private fun onMain(test: (EquipmentViewModel, FakeEquipment) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val views = ViewModelStore()
        try {
            instrumentation.runOnMainSync {
                val repo = FakeEquipment()
                val vm = EquipmentViewModel(repo)
                views.put("equipment", vm)
                test(vm, repo)
            }
        } finally {
            instrumentation.runOnMainSync { views.clear() }
        }
    }

    @Test fun changingSiteCancelsAnOldReadAndLimitsSelectionToTheCurrentSite() = onMain { vm, repo ->
        val delayed = CompletableDeferred<Unit>()
        repo.pendingRead = delayed
        vm.selectSite("north")
        assertTrue(vm.state.value.loading)
        repo.pendingRead = null
        vm.selectSite("south")
        delayed.complete(Unit)
        assertEquals(listOf("other"), vm.state.value.active.map { it.id })
        vm.choose("north", "first") { _, _ -> fail("Equipo de otro local") }
        var selected: Pair<String, String>? = null
        vm.choose("south", "other") { site, name -> selected = site to name }
        assertEquals("south" to "Compresor", selected)
        vm.selectSite(null)
        assertTrue(vm.state.value.rows.isEmpty())
    }

    @Test fun equipmentSaveKeepsInputAfterFailureAndSelectsTheNewEquipmentAfterRetry() = onMain { vm, repo ->
        repo.failRead = true
        vm.selectSite("north")
        assertNotNull(vm.state.value.loadError)
        repo.failRead = false
        vm.refresh()
        assertNull(vm.state.value.loadError)
        assertEquals(listOf("first"), vm.state.value.active.map { it.id })
        vm.openForm()
        vm.save("north") { _, _ -> fail("Formulario incompleto") }
        vm.setName("  Unidad 2 ")
        vm.setLocation(" Azotea ")
        repo.failSave = true
        vm.save("north") { _, _ -> fail("El servicio falló") }
        assertTrue(vm.state.value.editing)
        assertEquals("  Unidad 2 ", vm.state.value.name)
        assertNotNull(vm.state.value.saveError)
        repo.failSave = false
        var selected: Pair<String, String>? = null
        vm.save("north") { site, name -> selected = site to name }
        assertEquals("north" to "Unidad 2", selected)
        assertEquals("Azotea", vm.state.value.rows.last().location)
        assertFalse(vm.state.value.editing)
    }
}
