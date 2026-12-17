package dev.ubmode.garage.domain

fun isRideable(garage: Garage): Boolean = garage.wears.none { it.urgency(garage.odometer) == Urgency.OVERDUE }
