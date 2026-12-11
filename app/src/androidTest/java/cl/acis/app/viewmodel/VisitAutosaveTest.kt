package cl.acis.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cl.acis.app.data.local.EvidenceStore
import cl.acis.app.data.OrderRepository
import cl.acis.app.model.Order
import cl.acis.app.model.Stage
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VisitAutosaveTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private class Repository : OrderRepository {
        var order = Order(id=1,stage=Stage.ACTIVE,site="Local de prueba")
        var saves = 0
        var fail = false
        override suspend fun delete(id:Long) {error("No se utiliza en esta prueba")}
        override suspend fun all() = listOf(order)
        override suspend fun save(order: Order): Long {
            if(fail) error("Sin espacio")
            saves++
            this.order=order
            return order.id
        }
    }
    private fun checkVisit(action:(VisitViewModel,OrderSession,Repository)->Unit) {
        val repository=Repository()
        val store=ViewModelStore()
        try {
            instrumentation.runOnMainSync {
                val session = OrderSession(repository, "Técnico")
                store.put("list", OrderListViewModel(session))
                val vm=VisitViewModel(session,EvidenceStore(instrumentation.targetContext),SavedStateHandle())
                store.put("test",vm)
                vm.open(repository.order)
                action(vm,session,repository)
            }
        } finally {instrumentation.runOnMainSync {store.clear()} }
    }
    @Test fun backSavesIncompleteVisitWithoutFinishingIt() = checkVisit { vm,_,repo ->
        vm.change(vm.draft.value.copy(diagnosis="Diagnóstico sin terminar",materials="Material de prueba"))
        var returned=false
        vm.saveVisitBeforeLeaving(1) {returned=true}
        assertTrue(returned)
        assertEquals(1,repo.saves)
        assertEquals(Stage.ACTIVE,repo.order.stage)
        assertEquals("Diagnóstico sin terminar",repo.order.diagnosis)
        assertEquals("Material de prueba",repo.order.materials)
        assertEquals(0L,repo.order.departure)
    }
    @Test fun saveFailureKeepsFormAndDoesNotNavigate() = checkVisit { vm,session,repo ->
        repo.fail=true
        vm.change(vm.draft.value.copy(work="Trabajo pendiente de guardar"))
        var returned=false
        vm.saveVisitBeforeLeaving(1) {returned=true}
        assertFalse(returned)
        assertEquals("Trabajo pendiente de guardar",vm.draft.value.work)
        assertFalse(session.state.value.busy)
        assertNotNull(session.state.value.message)
    }
    @Test fun unchangedVisitReturnsWithoutAnotherWrite() = checkVisit { vm,_,repo ->
        var returned=false
        vm.saveVisitBeforeLeaving(1) {returned=true}
        assertTrue(returned)
        assertEquals(0,repo.saves)
    }

    @Test fun returnedVisitKeepsItsReasonUntilItIsResubmitted() = checkVisit { vm, session, repo ->
        val returned = repo.order.copy(
            correctionReason = "Describir la limpieza",
            arrival = 1000,
            departure = 2000,
            diagnosis = "Filtro obstruido",
            work = "Limpieza inicial",
            photos = listOf("evidencia.jpg")
        )
        repo.order = returned
        session.update { it.copy(orders = listOf(returned)) }
        vm.open(returned)

        vm.change(returned.copy(work = "Limpieza y revisión del filtro"))
        var left = false
        vm.saveVisitBeforeLeaving(returned.id) { left = true }
        assertTrue(left)
        assertEquals("Devuelta para corregir", repo.order.statusLabel)
        vm.open(repo.order)

        var sent = false
        vm.finish { sent = true }
        assertTrue(sent)
        assertEquals(Stage.DONE, repo.order.stage)
        assertNull(repo.order.correctionReason)
        assertEquals(2000L, repo.order.departure)
        assertEquals(returned.evidencePhotos, repo.order.evidencePhotos)
    }

    @Test fun restoredVisitDraftStaysIndependentFromConfirmationAndCanBeSaved() = checkVisit { _,session,repo ->
        val draft = repo.order.copy(diagnosis = "Avance recuperado")
        val store = ViewModelStore()
        try {
            val visit = VisitViewModel(
                session, EvidenceStore(instrumentation.targetContext), SavedStateHandle(mapOf("draft" to draft))
            )
            val confirmation = ConfirmationViewModel(session, SavedStateHandle())
            store.put("restoredVisit", visit)
            store.put("confirmation", confirmation)
            confirmation.change(Order(id = 2, customer = "Otra orden"))
            assertEquals(draft, visit.draft.value)

            var returned = false
            visit.saveVisitBeforeLeaving(draft.id) { returned = true }
            assertTrue(returned)
            assertEquals(draft, repo.order)
        } finally {
            store.clear()
        }
    }
}
