package de.mm20.launcher2.aitags

import de.mm20.launcher2.search.Application

internal enum class TagAction { Add, Replace, Skip }

/**
 * The eligibility matrix, independent of any app object.
 *
 * | manual tags | AI tags | composite off | composite on |
 * |---|---|---|---|
 * | none | none | add | add |
 * | none | below max | skip | add |
 * | none | at max | skip | skip |
 * | exist | any | protect ? skip : replace | add while below max |
 */
internal fun decideAction(
    manualTagCount: Int,
    aiTagCount: Int,
    protectManualTags: Boolean,
    compositeTags: Boolean,
    maxTags: Int,
): TagAction {
    if (manualTagCount == 0 && aiTagCount == 0) return TagAction.Add
    val aiTagsLeft = aiTagCount < maxTags
    if (compositeTags) return if (aiTagsLeft) TagAction.Add else TagAction.Skip
    if (manualTagCount == 0) return TagAction.Skip
    return if (protectManualTags) TagAction.Skip else TagAction.Replace
}

internal fun selectCandidates(
    apps: List<Application>,
    userTags: Map<String, List<String>>,
    aiTags: Map<String, List<String>>,
    protectManualTags: Boolean,
    compositeTags: Boolean,
    maxTags: Int,
): List<AiTaggingCandidate> = apps.mapNotNull { app ->
    val action = decideAction(
        manualTagCount = userTags[app.key].orEmpty().size,
        aiTagCount = aiTags[app.key].orEmpty().size,
        protectManualTags = protectManualTags,
        compositeTags = compositeTags,
        maxTags = maxTags,
    )
    when (action) {
        TagAction.Add -> AiTaggingCandidate.Add(app)
        TagAction.Replace -> AiTaggingCandidate.Replace(app)
        TagAction.Skip -> null
    }
}
