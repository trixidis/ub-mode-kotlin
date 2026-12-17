package dev.ubmode.garage.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class ReportTest {
    private val garage = Garage.starter().ride(Km(2300))

    @Test fun `overdue parts are listed by name`() = assertEquals(listOf("Chain"), overdueNames(garage))
    @Test fun `soon parts are listed by name`() = assertEquals(listOf("Brake pads"), soonNames(garage))
    @Test fun `names come sorted`() =
        assertEquals(listOf("Brake pads", "Chain"), overdueNames(garage.ride(Km(300))))
}
