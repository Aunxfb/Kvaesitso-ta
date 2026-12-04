package de.mm20.launcher2.aitags

import org.junit.Assert.assertEquals
import org.junit.Test

class ResponseParserTest {

    @Test
    fun `parses a plain json object`() {
        val result = ResponseParser.parse("""{"com.example.app":["Games","Tools"]}""")
        assertEquals(mapOf("com.example.app" to listOf("Games", "Tools")), result)
    }

    @Test
    fun `parses a fenced json object`() {
        val content = """
            ```json
            {"com.example.app":["Games"]}
            ```
        """.trimIndent()
        val result = ResponseParser.parse(content)
        assertEquals(mapOf("com.example.app" to listOf("Games")), result)
    }

    @Test(expected = AiTaggingFailure.InvalidResponse::class)
    fun `rejects non json`() {
        ResponseParser.parse("Sure! Here are the tags you asked for.")
    }

    @Test(expected = AiTaggingFailure.InvalidResponse::class)
    fun `rejects a top level array`() {
        ResponseParser.parse("""[{"package":"com.example.app","tags":["Games"]}]""")
    }

    @Test(expected = AiTaggingFailure.InvalidResponse::class)
    fun `rejects a string value`() {
        ResponseParser.parse("""{"com.example.app":"Games"}""")
    }

    @Test(expected = AiTaggingFailure.InvalidResponse::class)
    fun `rejects non string tags`() {
        ResponseParser.parse("""{"com.example.app":[1,2]}""")
    }

    @Test
    fun `accepts an empty object`() {
        assertEquals(emptyMap<String, List<String>>(), ResponseParser.parse("{}"))
    }
}
