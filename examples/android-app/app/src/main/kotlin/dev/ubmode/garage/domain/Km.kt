package dev.ubmode.garage.domain

/** A distance ridden or read on the odometer. Never negative. */
@JvmInline
value class Km(private val value: Int) : Comparable<Km> {
    init { require(value >= 0) { "distance cannot be negative: $value" } }

    operator fun plus(other: Km) = Km(value + other.value)
    operator fun minus(other: Km) = Km(value - other.value)
    override fun compareTo(other: Km) = value.compareTo(other.value)
    override fun toString() = "$value km"
}

/** Boundary: text typed by the rider becomes a [Km], or nothing. */
fun parseDistance(text: String): Km? = text.trim()
    .takeIf { it.all(Char::isDigit) }
    ?.toIntOrNull()
    ?.let(::Km)
