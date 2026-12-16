package dev.ubmode.garage.domain

fun gearAdvice(cadence: Int, low: Int, high: Int, climbing: Boolean, tired: Boolean): String = when {
    climbing && tired -> "lowest gear"
    climbing -> "shift down"
    cadence < low -> "shift down"
    cadence > high -> "shift up"
    tired -> "ease off"
    else -> "keep going"
}
