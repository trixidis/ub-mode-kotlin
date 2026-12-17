package dev.ubmode.garage.domain

enum class Urgency { OK, SOON, OVERDUE }

/** A part that needs a service every [interval], with a warning [warnBefore] it is due. */
data class Part(val name: String, val interval: Km, val warnBefore: Km) {
    init { require(warnBefore < interval) { "$name: warning window must be shorter than the interval" } }
}

/** A part and the odometer reading at its last service. */
data class Wear(val part: Part, val servicedAt: Km) {
    val dueAt: Km get() = servicedAt + part.interval

    fun urgency(odometer: Km): Urgency = when {
        odometer >= dueAt -> Urgency.OVERDUE
        odometer + part.warnBefore >= dueAt -> Urgency.SOON
        else -> Urgency.OK
    }
}

/** The whole state of the bike: where the odometer is, and when each part was serviced. */
data class Garage(val odometer: Km, val wears: List<Wear>) {
    fun ride(distance: Km) = copy(odometer = odometer + distance)

    fun service(partName: String): Garage {
        val index = wears.indexOfFirst { it.part.name == partName }
        require(index >= 0) { "unknown part: $partName" }
        return copy(wears = wears.toMutableList().apply { set(index, get(index).copy(servicedAt = odometer)) })
    }

    companion object {
        private const val CHAIN_KM = 1000
        private const val BRAKE_PADS_KM = 2500
        private const val TYRES_KM = 4000

        /** Warn when a tenth of the interval is left. */
        private const val WARNING_SHARE = 10

        private fun part(name: String, interval: Int) = Part(name, Km(interval), Km(interval / WARNING_SHARE))

        fun starter() = Garage(
            odometer = Km(0),
            wears = listOf(
                part("Chain", CHAIN_KM),
                part("Brake pads", BRAKE_PADS_KM),
                part("Tyres", TYRES_KM),
            ).map { Wear(it, servicedAt = Km(0)) },
        )
    }
}
