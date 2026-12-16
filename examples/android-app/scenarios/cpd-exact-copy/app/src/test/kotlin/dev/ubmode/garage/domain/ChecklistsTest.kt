package dev.ubmode.garage.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class ChecklistsTest {
    @Test fun `both checklists cover thirteen items`() =
        assertEquals(listOf(13, 13), listOf(roadChecklist.size, gravelChecklist.size))
}
