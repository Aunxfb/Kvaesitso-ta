package de.mm20.launcher2.aitags

import de.mm20.launcher2.search.Application

sealed interface AiTaggingCandidate {
    val app: Application

    /** Add AI tags, keeping whatever the app already has. */
    data class Add(override val app: Application) : AiTaggingCandidate

    /** Replace all tags on the app. Only used when protection is off and composite is off. */
    data class Replace(override val app: Application) : AiTaggingCandidate
}

data class AiTaggingPreview(
    val totalApps: Int = 0,
    val eligible: Int = 0,
    val replace: Int = 0,
    val untagged: Int = 0,
    val skipped: Int = 0,
    val hasTags: Boolean = false,
)

enum class AiTaggingPhase {
    Preparing,
    WaitingForModel,
    Writing,
    Done,
}

data class AiTaggingProgress(
    val phase: AiTaggingPhase,
    val processed: Int = 0,
    val total: Int = 0,
    val tagged: Int = 0,
    val currentAppLabel: String? = null,
)

data class AiTaggingResult(
    val total: Int = 0,
    val tagged: Int = 0,
    val noMatch: Int = 0,
    val failed: Int = 0,
    val cancelled: Boolean = false,
    val failure: AiTaggingFailure? = null,
)

sealed interface AiTaggingRunState {
    data object Idle : AiTaggingRunState

    data class Running(val progress: AiTaggingProgress) : AiTaggingRunState

    data class Finished(val result: AiTaggingResult) : AiTaggingRunState
}
