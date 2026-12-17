package dev.ubmode.garage.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class LongRideTest {
    @Test fun `ninety-nine km is not long`() = assertEquals(false, isLongRide(Km(99)))
    @Test fun `one hundred km is long`() = assertEquals(true, isLongRide(Km(100)))
}
