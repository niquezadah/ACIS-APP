package cl.acis.app.viewmodel

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import cl.acis.app.data.CatalogRepository
import cl.acis.app.data.OrderRepository
import cl.acis.app.data.local.AddressCoordinates
import cl.acis.app.data.remote.Daily
import cl.acis.app.data.remote.Event
import cl.acis.app.data.remote.Forecast
import cl.acis.app.data.remote.Weather
import cl.acis.app.model.Catalog
import cl.acis.app.model.Order
import cl.acis.app.model.Site
import cl.acis.app.model.Technician
import cl.acis.app.repository.ForecastRepository
import java.io.IOException
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class OrderExtrasViewModelsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun withViews(test: (ViewModelStore) -> Unit) {
        val views = ViewModelStore()
        try {
            test(views)
        } finally {
            instrumentation.runOnMainSync { views.clear() }
        }
    }

    @Test fun historyRefreshesWhenOpenedAndKeepsCachedEventsIfTheReadFails() = withViews { views ->
        instrumentation.runOnMainSync {
            val event = Event("Técnico QA", "ACTIVE", 1000)
            var failed = false
            var reads = 0
            val vm = OrderHistoryViewModel {
                assertEquals(42L, it)
                reads++
                if (failed) throw IOException()
                listOf(event)
            }
            views.put("history", vm)
            vm.refresh(42, false)
            assertEquals(0, reads)
            vm.toggle()
            vm.refresh(42, vm.state.value.expanded)
            assertEquals(listOf(event), vm.state.value.events)
            failed = true
            vm.refresh(42, true)
            assertEquals(listOf(event), vm.state.value.events)
            assertTrue(vm.state.value.message.isNotBlank())
        }
    }

    @Test fun forecastValidatesDatesAndCoordinatesAndOnlyShowsTheLatestResult() = withViews { views ->
        val today = LocalDate.now()
        var calls = 0
        val api = object : Weather {
            override suspend fun day(lat: Double, lon: Double, start: String, end: String): Forecast {
                calls++
                assertEquals(start, end)
                if (lat == -37.0) throw IOException()
                return Forecast(Daily(listOf(1.0), listOf(30.0)))
            }
        }
        val vm = ForecastViewModel(ForecastRepository(api))
        instrumentation.runOnMainSync {
            views.put("forecast", vm)
            vm.load("100", "-73", today.toString())
            assertEquals("", vm.state.value)
            vm.load("-36", "-73", today.minusDays(1).toString())
            assertTrue(vm.state.value.contains("16 días"))
            vm.load("-38", "-73", today.toString())
            vm.load("-36", "-73", today.toString())
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(650))
        assertEquals(1, calls)
        assertTrue(vm.state.value.contains("1.0 mm"))
        instrumentation.runOnMainSync { vm.load("-37", "-73", today.toString()) }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(650))
        assertEquals("Pronóstico no disponible.", vm.state.value)
    }

    @Test fun addressResultsNeverReplaceTheCoordinatesOfAnotherSelectedSite() = withViews { views ->
        instrumentation.runOnMainSync {
            val orders = object : OrderRepository {
                override suspend fun all() = emptyList<Order>()
                override suspend fun save(order: Order): Long = error("Solo geocodificación")
                override suspend fun delete(id: Long) = error("Solo geocodificación")
            }
            val catalogs = object : CatalogRepository {
                override suspend fun read() = Catalog()
                override suspend fun saveSite(value: Site) = error("Solo geocodificación")
                override suspend fun saveTechnician(value: Technician) = error("Solo geocodificación")
            }
            val delayed = CompletableDeferred<AddressCoordinates?>()
            val vm = OrderFormViewModel(OrderSession(orders, "Jefatura"), catalogs, SavedStateHandle()) {
                if (it == "Centro") delayed.await() else AddressCoordinates(-37.0, -73.0)
            }
            views.put("form", vm)
            vm.change(Order(siteId = "old", address = "Centro"))
            vm.lookUpSite()
            vm.change(Order(siteId = "new", address = "Puerto"))
            vm.lookUpSite()
            delayed.complete(AddressCoordinates(-35.0, -72.0))
            assertEquals("new", vm.draft.value.siteId)
            assertEquals("-37.0", vm.draft.value.latitude)
            assertEquals("-73.0", vm.draft.value.longitude)
            assertFalse(vm.state.value.locating)
        }
    }
}
