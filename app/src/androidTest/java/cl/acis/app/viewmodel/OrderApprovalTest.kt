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
class OrderApprovalTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val pending = Order(
        id = 1, stage = Stage.DONE, arrival = 100, departure = 200,
        location = "Ubicación de prueba", photos = listOf("evidencia.jpg")
    )

    private class Repository(var order: Order) : OrderRepository {
        var saves = 0
        override suspend fun all() = listOf(order)
        override suspend fun delete(id: Long) = error("No se utiliza en esta prueba")
        override suspend fun save(order: Order): Long {
            saves++
            this.order = order
            return order.id
        }
    }

    private fun scenario(order: Order = pending, test: (OrderSession, OrderDetailViewModel, ConfirmationViewModel, Repository) -> Unit) {
        val repository = Repository(order)
        val store = ViewModelStore()
        try {
            instrumentation.runOnMainSync {
                val session = OrderSession(repository, "Técnico")
                store.put("list", OrderListViewModel(session))
                val detail = OrderDetailViewModel(session, EvidenceStore(instrumentation.targetContext))
                val confirmation = ConfirmationViewModel(session, SavedStateHandle())
                store.put("detail", detail)
                store.put("confirmation", confirmation)
                confirmation.change(order)
                test(session, detail, confirmation, repository)
            }
        } finally {
            instrumentation.runOnMainSync { store.clear() }
        }
    }

    @Test fun confirmationAndClosureAreSeparateAndCannotBeRepeated() = scenario { session, detail, confirmation, repo ->
        session.update { it.copy(role = "Jefatura") }
        detail.approveAndClose(pending.id)
        detail.advance(pending, Stage.CLOSED)
        assertEquals(0, repo.saves)

        session.update { it.copy(role = "Cliente") }
        confirmation.registerConfirmation(pending.id, false) { fail("Formulario inválido") }
        assertEquals(setOf("customer", "accepted"), confirmation.errors.value.keys)
        confirmation.change(pending.copy(customer = " Ana ", feedback = "Conforme"))
        confirmation.registerConfirmation(pending.id, true) {}
        val confirmed = pending.copy(customer = "Ana", feedback = "Conforme", customerConfirmed = true)
        assertEquals(confirmed, repo.order)

        confirmation.registerConfirmation(pending.id, true) { fail("Conformidad repetida") }
        detail.approveAndClose(pending.id)
        session.update { it.copy(role = "Técnico") }
        detail.approveAndClose(pending.id)
        assertEquals(1, repo.saves)

        session.update { it.copy(role = "Jefatura") }
        detail.approveAndClose(pending.id)
        detail.approveAndClose(pending.id)
        assertEquals(2, repo.saves)
        assertEquals(confirmed.copy(stage = Stage.CLOSED), repo.order)
    }

    @Test fun wrongStageAndWrongConfirmationRoleAreRejected() = scenario(
        pending.copy(stage = Stage.ACTIVE, customerConfirmed = true)
    ) { session, detail, confirmation, repo ->
        session.update { it.copy(role = "Jefatura") }
        detail.approveAndClose(pending.id)
        session.update { it.copy(role = "Cliente") }
        confirmation.registerConfirmation(pending.id, true) { fail("Etapa incorrecta") }
        assertEquals(0, repo.saves)
    }

    @Test fun technicianCannotRegisterConfirmation() = scenario { _, _, confirmation, repo ->
        confirmation.change(pending.copy(customer = "Ana"))
        confirmation.registerConfirmation(pending.id, true) { fail("Perfil incorrecto") }
        assertEquals(0, repo.saves)
    }
}
