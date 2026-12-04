package de.mm20.launcher2.aitags

import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal data class PromptApp(
    val packageName: String,
    val label: String,
    val storeUrl: String?,
)

/**
 * Builds the chat messages for one batch. The answer shape is part of the contract: the parser
 * rejects anything else.
 */
internal class PromptBuilder(
    private val allowNewTags: Boolean,
    private val maxTags: Int,
) {

    fun messages(apps: List<PromptApp>, existingTags: List<String>): List<ChatMessage> {
        val systemPrompt = buildString {
            appendLine("You assign category tags to Android apps.")
            appendLine(
                "Answer with a single JSON object. Each key is an exact package name from the input. " +
                        "Each value is an array of at most $maxTags tag strings."
            )
            appendLine("Rules:")
            appendLine("- Prefer the existing tags listed below and copy their spelling exactly.")
            if (allowNewTags) {
                appendLine("- Only if no existing tag fits, create one short new tag (2-32 characters).")
            } else {
                appendLine("- Only use the existing tags listed below. Never create a tag.")
            }
            appendLine("- Never use generic tags like Other, Misc, Uncategorized or Unknown.")
            appendLine("- Do not write anything outside the JSON object.")
            if (existingTags.isEmpty()) {
                appendLine("No tags exist yet.")
            } else {
                appendLine("Existing tags: " + existingTags.joinToString(", "))
            }
        }

        val payload = buildJsonObject {
            put("apps", buildJsonArray {
                for (app in apps) {
                    addJsonObject {
                        put("package", app.packageName)
                        put("label", app.label)
                        app.storeUrl?.let { put("store", it) }
                    }
                }
            })
        }

        return listOf(
            ChatMessage(role = "system", content = systemPrompt),
            ChatMessage(role = "user", content = payload.toString()),
        )
    }
}
