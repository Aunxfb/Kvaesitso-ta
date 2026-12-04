package de.mm20.launcher2.aitags

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Parses the model's answer, which is a JSON object of package name to tag array. Anything that is
 * not exactly that shape is rejected: silently accepting a different shape would write wrong tags.
 */
object ResponseParser {

    fun parse(content: String): Map<String, List<String>> {
        val jsonText = stripCodeFence(content)
        val element = try {
            Json.parseToJsonElement(jsonText)
        } catch (e: SerializationException) {
            throw AiTaggingFailure.InvalidResponse
        } catch (e: IllegalArgumentException) {
            throw AiTaggingFailure.InvalidResponse
        }

        val obj = element as? JsonObject ?: throw AiTaggingFailure.InvalidResponse
        val result = LinkedHashMap<String, List<String>>()
        for ((packageName, value) in obj) {
            val array = value as? JsonArray ?: throw AiTaggingFailure.InvalidResponse
            result[packageName] = array.map { item ->
                val primitive = item as? JsonPrimitive
                if (primitive == null || !primitive.isString) {
                    throw AiTaggingFailure.InvalidResponse
                }
                primitive.content
            }
        }
        return result
    }

    private fun stripCodeFence(content: String): String {
        val trimmed = content.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val lines = trimmed.lines().toMutableList()
        lines.removeAt(0)
        if (lines.lastOrNull()?.trim()?.startsWith("```") == true) {
            lines.removeAt(lines.lastIndex)
        }
        return lines.joinToString("\n").trim()
    }
}
