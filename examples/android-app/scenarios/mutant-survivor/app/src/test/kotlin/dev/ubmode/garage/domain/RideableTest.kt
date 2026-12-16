package dev.ubmode.garage.domain

import kotlin.test.Test
import kotlin.test.assertTrue

class RideableTest {
    @Test fun `a freshly serviced bike is rideable`() = assertTrue(isRideable(Garage.starter()))
}
