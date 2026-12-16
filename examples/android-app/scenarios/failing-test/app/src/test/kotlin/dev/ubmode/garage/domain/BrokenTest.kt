package dev.ubmode.garage.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class BrokenTest {
    @Test fun `the chain lasts forever`() = assertEquals(Km(0), Garage.starter().wears.first().dueAt)
}
