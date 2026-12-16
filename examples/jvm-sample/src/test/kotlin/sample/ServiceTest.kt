package sample

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ServiceTest {
    private val chain = Service(interval = Km(1000), warnBefore = Km(100))

    @Test fun `fresh service is ok`() = assertEquals(Urgency.OK, chain.urgency(Km(5000), Km(5000)))
    @Test fun `just before the warning window is ok`() = assertEquals(Urgency.OK, chain.urgency(Km(0), Km(899)))
    @Test fun `entering the warning window is soon`() = assertEquals(Urgency.SOON, chain.urgency(Km(0), Km(900)))
    @Test fun `last km before the interval is soon`() = assertEquals(Urgency.SOON, chain.urgency(Km(0), Km(999)))
    @Test fun `reaching the interval is overdue`() = assertEquals(Urgency.OVERDUE, chain.urgency(Km(0), Km(1000)))
    @Test fun `odometer before the last service is rejected`() {
        assertFailsWith<IllegalArgumentException> { chain.urgency(Km(10), Km(5)) }
    }
    @Test fun `negative distance names the value`() {
        val error = assertFailsWith<IllegalArgumentException> { Km(-3) }
        assertEquals("distance cannot be negative: -3", error.message)
    }
}
