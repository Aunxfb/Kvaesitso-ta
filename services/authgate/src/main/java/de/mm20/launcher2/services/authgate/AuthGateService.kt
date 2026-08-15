package de.mm20.launcher2.services.authgate

import android.content.Context
import de.mm20.launcher2.search.SavableSearchable
import kotlinx.coroutines.flow.Flow

interface AuthGateService {

    /**
     * Returns the keys of all apps that require authentication before launching.
     */
    fun getAuthRequiredKeys(): Flow<Set<String>>

    /**
     * Marks a searchable (app) as requiring authentication before launching.
     */
    fun setAuthRequired(searchable: SavableSearchable, required: Boolean)

    /**
     * Returns true if the given searchable must be authenticated before it can be launched.
     * This is the case if launch gating is enabled and the searchable is an app that was
     * marked as auth-required.
     */
    suspend fun isLaunchGated(searchable: SavableSearchable): Boolean

    /**
     * Returns true if the user has successfully authenticated within the configured session
     * timeout. Always returns false when the session timeout is disabled (0 minutes).
     */
    suspend fun isAuthorized(): Boolean

    /**
     * Records the current time as the last successful authentication.
     */
    fun markAuthorized()

    /**
     * Prompts the user to authenticate using the device credential (biometric and/or
     * PIN/pattern/password) and returns true on success.
     *
     * Returns false without prompting if the device has no usable secure credential
     * (fail-closed) or if the prompt is cancelled.
     */
    suspend fun requireAuth(context: Context, title: String, subtitle: String?): Boolean
}
