package de.mm20.launcher2.aitags

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagResolverTest {

    private fun resolver(
        existing: List<String> = listOf("Games", "Tools", "Media"),
        allowNewTags: Boolean = false,
        maxTags: Int = 3,
    ) = TagResolver(existing, allowNewTags, maxTags)

    @Test
    fun `existing tags win and keep their spelling`() {
        val result = resolver().resolve(listOf("games"), emptyList())
        assertEquals(listOf("Games"), result)
    }

    @Test
    fun `invented tags are dropped when new tags are not allowed`() {
        val result = resolver().resolve(listOf("Gardening", "Games"), emptyList())
        assertEquals(listOf("Games"), result)
    }

    @Test
    fun `invented tags are accepted when new tags are allowed`() {
        val result = resolver(allowNewTags = true).resolve(listOf("Gardening"), emptyList())
        assertEquals(listOf("Gardening"), result)
    }

    @Test
    fun `new tags are capped per run and shared across apps`() {
        val resolver = resolver(allowNewTags = true, maxTags = 5)
        repeat(10) { index ->
            resolver.resolve(listOf("New tag $index"), emptyList())
        }
        val afterCap = resolver.resolve(listOf("Eleventh", "Games"), emptyList())
        assertEquals(listOf("Games"), afterCap)
    }

    @Test
    fun `stoplist tags are never created`() {
        val result = resolver(allowNewTags = true).resolve(
            listOf("Other", "misc", "Uncategorized", "Unknown"),
            emptyList(),
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `duplicates are removed`() {
        val result = resolver().resolve(listOf("Games", "games", "GAMES"), emptyList())
        assertEquals(listOf("Games"), result)
    }

    @Test
    fun `tags the app already has are dropped`() {
        val result = resolver().resolve(listOf("Games", "Tools"), listOf("games"))
        assertEquals(listOf("Tools"), result)
    }

    @Test
    fun `result is truncated to maxTags`() {
        val result = resolver(maxTags = 1).resolve(listOf("Games", "Tools", "Media"), emptyList())
        assertEquals(listOf("Games"), result)
    }

    @Test
    fun `tags are normalized`() {
        val result = resolver(allowNewTags = true).resolve(
            listOf("  Games   and  more  "),
            emptyList(),
        )
        assertEquals(listOf("Games and more"), result)
    }

    @Test
    fun `tags shorter than two characters are rejected`() {
        val result = resolver(allowNewTags = true).resolve(listOf("x", " ", "A B"), emptyList())
        assertEquals(listOf("A B"), result)
    }

    @Test
    fun `new tags become canonical for later apps`() {
        val resolver = resolver(allowNewTags = true)
        resolver.resolve(listOf("Gardening"), emptyList())
        val second = resolver.resolve(listOf("gardening"), emptyList())
        assertEquals(listOf("Gardening"), second)
    }
}
