package de.mm20.launcher2.aitags

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.mm20.launcher2.preferences.ai.AiTaggingSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Enqueues the install worker. It does not read app data and never touches the network itself.
 */
class AiTaggingInstallReceiver : BroadcastReceiver(), KoinComponent {

    private val settings: AiTaggingSettings by inject()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_PACKAGE_ADDED) return
        // Updates replace an existing install; only genuinely new apps are tagged.
        if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val delaySeconds = withTimeoutOrNull(SETTINGS_TIMEOUT_MILLIS) {
                    settings.first().installDelaySeconds
                } ?: DEFAULT_DELAY_SECONDS
                AiTaggingInstallWorker.enqueue(context.applicationContext, delaySeconds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val SETTINGS_TIMEOUT_MILLIS = 2_000L
        const val DEFAULT_DELAY_SECONDS = 120
    }
}
