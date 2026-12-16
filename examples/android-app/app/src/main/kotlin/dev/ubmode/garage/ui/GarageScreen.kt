package dev.ubmode.garage.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ubmode.garage.presentation.GarageUiState
import dev.ubmode.garage.presentation.GarageViewModel
import dev.ubmode.garage.presentation.PartRow

@Composable
fun GarageRoute(viewModel: GarageViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    GarageScreen(state, viewModel::onRideInputChanged, viewModel::onRide, viewModel::onService)
}

@Composable
fun GarageScreen(
    state: GarageUiState,
    onRideInputChanged: (String) -> Unit,
    onRide: () -> Unit,
    onService: (String) -> Unit,
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Odometer: ${state.odometer}", style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.rideInput,
                onValueChange = onRideInputChanged,
                label = { Text("Ride (km)") },
                supportingText = state.error?.let { { Text(it) } },
                isError = state.error != null,
            )
            Button(onClick = onRide) { Text("Ride") }
        }
        state.rows.forEach { PartCard(it, onService) }
    }
}

@Composable
private fun PartCard(row: PartRow, onService: (String) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(row.name, style = MaterialTheme.typography.titleMedium)
                Text("${row.urgency} · due at ${row.dueAt}")
            }
            TextButton(onClick = { onService(row.name) }) { Text("Serviced") }
        }
    }
}
