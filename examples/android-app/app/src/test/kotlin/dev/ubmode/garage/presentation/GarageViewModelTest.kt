package dev.ubmode.garage.presentation

import dev.ubmode.garage.domain.Urgency
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GarageViewModelTest {
    private val viewModel = GarageViewModel()
    private val state get() = viewModel.state.value

    private fun row(name: String) = state.rows.first { it.name == name }

    @Test fun `starts at zero with every part ok`() {
        assertEquals("0 km", state.odometer)
        assertEquals(listOf(Urgency.OK), state.rows.map { it.urgency }.distinct())
        assertEquals("1000 km", row("Chain").dueAt)
        assertEquals("", state.rideInput)
        assertNull(state.error)
    }

    @Test fun `typing a ride only updates the input`() {
        viewModel.onRideInputChanged("90")
        assertEquals("90", state.rideInput)
        assertEquals("0 km", state.odometer)
    }

    @Test fun `riding adds the distance and clears the input`() {
        viewModel.onRideInputChanged("950")
        viewModel.onRide()
        assertEquals("950 km", state.odometer)
        assertEquals(Urgency.SOON, row("Chain").urgency)
        assertEquals("", state.rideInput)
    }

    @Test fun `an invalid ride shows an error and keeps the odometer`() {
        viewModel.onRideInputChanged("far")
        viewModel.onRide()
        assertEquals("Enter a distance in km", state.error)
        assertEquals("far", state.rideInput)
        assertEquals("0 km", state.odometer)
    }

    @Test fun `a valid ride clears a previous error`() {
        viewModel.onRideInputChanged("far")
        viewModel.onRide()
        viewModel.onRideInputChanged("10")
        viewModel.onRide()
        assertNull(state.error)
    }

    @Test fun `servicing an overdue part makes it ok again`() {
        viewModel.onRideInputChanged("1200")
        viewModel.onRide()
        assertEquals(Urgency.OVERDUE, row("Chain").urgency)
        viewModel.onService("Chain")
        assertEquals(Urgency.OK, row("Chain").urgency)
        assertEquals("2200 km", row("Chain").dueAt)
    }
}
