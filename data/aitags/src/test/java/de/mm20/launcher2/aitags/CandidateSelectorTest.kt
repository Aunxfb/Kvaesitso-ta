package de.mm20.launcher2.aitags

import org.junit.Assert.assertEquals
import org.junit.Test

class CandidateSelectorTest {

    @Test
    fun `untagged apps are always eligible`() {
        assertEquals(TagAction.Add, decideAction(0, 0, protectManualTags = true, compositeTags = false, maxTags = 1))
        assertEquals(TagAction.Add, decideAction(0, 0, protectManualTags = false, compositeTags = true, maxTags = 1))
    }

    @Test
    fun `AI tagged apps are skipped when composite is off`() {
        assertEquals(
            TagAction.Skip,
            decideAction(0, 1, protectManualTags = true, compositeTags = false, maxTags = 3)
        )
    }

    @Test
    fun `AI tagged apps are extended when composite is on and below the cap`() {
        assertEquals(
            TagAction.Add,
            decideAction(0, 1, protectManualTags = true, compositeTags = true, maxTags = 3)
        )
    }

    @Test
    fun `AI tagged apps are skipped at the cap`() {
        assertEquals(
            TagAction.Skip,
            decideAction(0, 2, protectManualTags = true, compositeTags = true, maxTags = 2)
        )
    }

    @Test
    fun `manual tags are protected by default`() {
        assertEquals(
            TagAction.Skip,
            decideAction(2, 0, protectManualTags = true, compositeTags = false, maxTags = 3)
        )
    }

    @Test
    fun `composite adds alongside manual tags`() {
        assertEquals(
            TagAction.Add,
            decideAction(2, 0, protectManualTags = true, compositeTags = true, maxTags = 3)
        )
    }

    @Test
    fun `disabling protection allows replacement`() {
        assertEquals(
            TagAction.Replace,
            decideAction(2, 0, protectManualTags = false, compositeTags = false, maxTags = 3)
        )
    }

    @Test
    fun `composite wins over replacement`() {
        assertEquals(
            TagAction.Add,
            decideAction(2, 0, protectManualTags = false, compositeTags = true, maxTags = 3)
        )
    }
}
