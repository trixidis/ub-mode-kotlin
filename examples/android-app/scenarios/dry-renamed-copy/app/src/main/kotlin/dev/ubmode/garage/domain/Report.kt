package dev.ubmode.garage.domain

fun overdueNames(garage: Garage): List<String> {
    val late = garage.wears.filter { it.urgency(garage.odometer) == Urgency.OVERDUE }
    val names = late.map { it.part.name }
    return names.sorted()
}

fun soonNames(shed: Garage): List<String> {
    val close = shed.wears.filter { it.urgency(shed.odometer) == Urgency.SOON }
    val labels = close.map { it.part.name }
    return labels.sorted()
}
