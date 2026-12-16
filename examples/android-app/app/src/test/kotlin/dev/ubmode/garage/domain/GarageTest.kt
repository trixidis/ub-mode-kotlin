package dev.ubmode.garage.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class KmTest {
    @Test fun `negative distance is rejected with its value`() {
        val error = assertFailsWith<IllegalArgumentException> { Km(-1) }
        assertEquals("distance cannot be negative: -1", error.message)
    }

    @Test fun `distances add and subtract`() {
        assertEquals(Km(150), Km(100) + Km(50))
        assertEquals(Km(50), Km(100) - Km(50))
    }

    @Test fun `distances are ordered`() {
        assertEquals(listOf(Km(1), Km(2), Km(3)), listOf(Km(3), Km(1), Km(2)).sorted())
    }

    @Test fun `distance prints with its unit`() = assertEquals("1200 km", Km(1200).toString())
}

class ParseDistanceTest {
    @Test fun `digits around spaces parse`() = assertEquals(Km(42), parseDistance(" 42 "))
    @Test fun `zero parses`() = assertEquals(Km(0), parseDistance("0"))
    @Test fun `empty text is not a distance`() = assertNull(parseDistance(""))
    @Test fun `negative text is not a distance`() = assertNull(parseDistance("-5"))
    @Test fun `words are not a distance`() = assertNull(parseDistance("far"))
    @Test fun `overflowing number is not a distance`() = assertNull(parseDistance("99999999999"))
}

class PartTest {
    @Test fun `warning window must be shorter than the interval`() {
        val error = assertFailsWith<IllegalArgumentException> { Part("Chain", Km(100), Km(100)) }
        assertEquals("Chain: warning window must be shorter than the interval", error.message)
    }
}

class WearTest {
    private val chain = Wear(Part("Chain", interval = Km(1000), warnBefore = Km(100)), servicedAt = Km(5000))

    @Test fun `next service is due one interval after the last one`() = assertEquals(Km(6000), chain.dueAt)
    @Test fun `fresh service is ok`() = assertEquals(Urgency.OK, chain.urgency(Km(5000)))
    @Test fun `just before the warning window is ok`() = assertEquals(Urgency.OK, chain.urgency(Km(5899)))
    @Test fun `entering the warning window is soon`() = assertEquals(Urgency.SOON, chain.urgency(Km(5900)))
    @Test fun `last km before the interval is soon`() = assertEquals(Urgency.SOON, chain.urgency(Km(5999)))
    @Test fun `reaching the interval is overdue`() = assertEquals(Urgency.OVERDUE, chain.urgency(Km(6000)))
}

class GarageTest {
    private val garage = Garage.starter()

    @Test fun `starter garage tracks three parts serviced at zero`() {
        assertEquals(listOf("Chain", "Brake pads", "Tyres"), garage.wears.map { it.part.name })
        assertEquals(setOf(Km(0)), garage.wears.map { it.servicedAt }.toSet())
        assertEquals(Km(0), garage.odometer)
    }

    @Test fun `riding moves the odometer`() = assertEquals(Km(120), garage.ride(Km(100)).ride(Km(20)).odometer)

    @Test fun `servicing a part restarts its interval at the odometer`() {
        val serviced = garage.ride(Km(950)).service("Chain")
        assertEquals(Km(950), serviced.wears.first { it.part.name == "Chain" }.servicedAt)
        assertEquals(Km(0), serviced.wears.first { it.part.name == "Tyres" }.servicedAt)
    }

    @Test fun `servicing twice is the same as servicing once`() {
        val once = garage.ride(Km(300)).service("Tyres")
        assertEquals(once, once.service("Tyres"))
    }

    @Test fun `servicing an unknown part is refused`() {
        val error = assertFailsWith<IllegalArgumentException> { garage.service("Saddle") }
        assertEquals("unknown part: Saddle", error.message)
    }
}
