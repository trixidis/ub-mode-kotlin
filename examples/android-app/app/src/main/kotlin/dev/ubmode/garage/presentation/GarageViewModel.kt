package dev.ubmode.garage.presentation

import androidx.lifecycle.ViewModel
import dev.ubmode.garage.domain.Garage
import dev.ubmode.garage.domain.Urgency
import dev.ubmode.garage.domain.parseDistance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PartRow(val name: String, val urgency: Urgency, val dueAt: String)

data class GarageUiState(
    val odometer: String,
    val rows: List<PartRow>,
    val rideInput: String,
    val error: String?,
)

/** Holds the [Garage] and turns rider intents into a new [GarageUiState]. One writer: this class. */
class GarageViewModel(initial: Garage = Garage.starter()) : ViewModel() {
    private var garage = initial
    private var rideInput = ""
    private var error: String? = null
    private val _state = MutableStateFlow(render())
    val state: StateFlow<GarageUiState> = _state.asStateFlow()

    fun onRideInputChanged(text: String) {
        rideInput = text
        publish()
    }

    fun onRide() {
        val distance = parseDistance(rideInput)
        if (distance == null) {
            error = "Enter a distance in km"
        } else {
            garage = garage.ride(distance)
            rideInput = ""
            error = null
        }
        publish()
    }

    fun onService(partName: String) {
        garage = garage.service(partName)
        publish()
    }

    private fun publish() {
        _state.value = render()
    }

    private fun render() = GarageUiState(
        odometer = garage.odometer.toString(),
        rows = garage.wears.map { PartRow(it.part.name, it.urgency(garage.odometer), it.dueAt.toString()) },
        rideInput = rideInput,
        error = error,
    )
}
