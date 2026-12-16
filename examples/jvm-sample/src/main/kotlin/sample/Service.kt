package sample

/** Distance a bike may ride after its last service before the next one is due. */
@JvmInline
value class Km(private val value: Int) : Comparable<Km> {
    init { require(value >= 0) { "distance cannot be negative: $value" } }
    operator fun minus(other: Km) = Km(value - other.value)
    override fun compareTo(other: Km) = value.compareTo(other.value)
}

enum class Urgency { OK, SOON, OVERDUE }

data class Service(val interval: Km, val warnBefore: Km)

/** The only rule of the domain: how urgent is the next service at this odometer reading. */
fun Service.urgency(lastService: Km, odometer: Km): Urgency {
    val ridden = odometer - lastService
    return when {
        ridden >= interval -> Urgency.OVERDUE
        ridden >= interval - warnBefore -> Urgency.SOON
        else -> Urgency.OK
    }
}
