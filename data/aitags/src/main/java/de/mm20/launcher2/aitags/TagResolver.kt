package de.mm20.launcher2.aitags

/**
 * Resolves model-proposed tags against the tag list that actually exists.
 *
 * Existing tags win: a case-insensitive match reuses the existing spelling. Invented tags are
 * dropped unless new tags are allowed, and even then they are capped per run so one bad answer
 * cannot flood the tag list.
 */
class TagResolver(
    existingTags: List<String>,
    private val allowNewTags: Boolean,
    private val maxTags: Int,
    private val maxNewTags: Int = MAX_NEW_TAGS_PER_RUN,
) {
    private val canonical = LinkedHashMap<String, String>()
    private var newTagsCreated = 0

    init {
        for (tag in existingTags) {
            canonical[tag.tagKey()] = tag
        }
    }

    /**
     * The tag list to show the model in later batches, including tags created during this run.
     */
    fun currentTags(): List<String> = canonical.values.toList()

    /**
     * @param proposed tags returned by the model for one app.
     * @param alreadyTagged every tag the app already has, from any source.
     */
    fun resolve(proposed: List<String>, alreadyTagged: Collection<String>): List<String> {
        val ownTags = alreadyTagged.mapTo(HashSet()) { it.tagKey() }
        val resolved = LinkedHashMap<String, String>()

        for (raw in proposed) {
            if (resolved.size >= maxTags) break
            val normalized = normalizeTag(raw) ?: continue
            val key = normalized.tagKey()
            if (key in ownTags) continue
            if (key in resolved) continue

            val existing = canonical[key]
            val tag = when {
                existing != null -> existing
                !allowNewTags -> continue
                key in STOPLIST -> continue
                newTagsCreated >= maxNewTags -> continue
                else -> {
                    canonical[key] = normalized
                    newTagsCreated++
                    normalized
                }
            }
            resolved[key] = tag
        }

        return resolved.values.toList()
    }

    companion object {
        const val MAX_NEW_TAGS_PER_RUN = 10
    }
}

private val WHITESPACE = Regex("\\s+")

private val STOPLIST = setOf("other", "uncategorized", "unknown", "misc")

private const val MIN_TAG_LENGTH = 2
private const val MAX_TAG_LENGTH = 32

internal fun String.tagKey(): String = trim().lowercase()

/**
 * Returns the display form of [tag], or null when it cannot be a tag at all.
 */
internal fun normalizeTag(tag: String): String? {
    val collapsed = tag.trim().replace(WHITESPACE, " ")
    if (collapsed.length !in MIN_TAG_LENGTH..MAX_TAG_LENGTH) return null
    if (collapsed.any { it.code < 0x20 || it.code == 0x7F }) return null
    return collapsed
}
