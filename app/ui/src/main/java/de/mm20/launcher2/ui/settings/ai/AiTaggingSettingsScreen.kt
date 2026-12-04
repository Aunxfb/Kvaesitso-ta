package de.mm20.launcher2.ui.settings.ai

import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import de.mm20.launcher2.aitags.AiTaggingFailure
import de.mm20.launcher2.aitags.AiTaggingPhase
import de.mm20.launcher2.aitags.AiTaggingPreview
import de.mm20.launcher2.aitags.AiTaggingProgress
import de.mm20.launcher2.aitags.AiTaggingResult
import de.mm20.launcher2.aitags.AiTaggingRunState
import de.mm20.launcher2.aitags.isLocalNetworkHost
import de.mm20.launcher2.aitags.toConnection
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.SmallMessage
import de.mm20.launcher2.ui.component.preferences.ListPreference
import de.mm20.launcher2.ui.component.preferences.Preference
import de.mm20.launcher2.ui.component.preferences.PreferenceCategory
import de.mm20.launcher2.ui.component.preferences.PreferenceScreen
import de.mm20.launcher2.ui.component.preferences.SwitchPreference
import de.mm20.launcher2.ui.component.preferences.TextPreference
import kotlinx.serialization.Serializable
import java.text.DateFormat
import java.util.Date

@Serializable
data class AiTaggingSettingsRoute(val openRunDialog: Boolean = false) : NavKey

@Composable
fun AiTaggingSettingsScreen(openRunDialog: Boolean = false) {
    val viewModel: AiTaggingSettingsScreenVM = viewModel()

    val settings by viewModel.settingsData.collectAsStateWithLifecycle()
    val apiKey by viewModel.apiKey.collectAsStateWithLifecycle()
    val credentialId by viewModel.credentialId.collectAsStateWithLifecycle()
    val testState by viewModel.testState.collectAsStateWithLifecycle()
    val runState by viewModel.runState.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val hasLocalNetworkPermission by viewModel.hasLocalNetworkPermission.collectAsStateWithLifecycle()

    var showRunDialog by remember { mutableStateOf(false) }
    var showRemoveConfirmation by remember { mutableStateOf(false) }

    val connection = remember(settings, apiKey, credentialId) {
        settings.toConnection(apiKey, credentialId)
    }
    val validated = connection.isConfigured &&
            settings.validationFingerprint == connection.fingerprint
    val localNetworkBlocked = remember(settings.baseUrl, hasLocalNetworkPermission) {
        isLocalNetworkHost(settings.baseUrl) && hasLocalNetworkPermission == false
    }
    val activity = LocalContext.current as? AppCompatActivity

    LaunchedEffect(openRunDialog) {
        if (openRunDialog) {
            viewModel.dismissRunResult()
            viewModel.loadPreview()
            showRunDialog = true
        }
    }

    PreferenceScreen(
        title = stringResource(R.string.preference_ai_tagging),
        helpUrl = "https://kvaesitso.mm20.de/docs/user-guide/concepts/ai-tagging",
    ) {
        if (localNetworkBlocked) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SmallMessage(
                        icon = R.drawable.warning_24px,
                        text = stringResource(R.string.ai_tagging_local_network_message),
                    )
                    TextButton(
                        onClick = {
                            activity?.let { viewModel.requestLocalNetworkPermission(it) }
                        },
                    ) {
                        Text(stringResource(R.string.ai_tagging_local_network_allow))
                    }
                }
            }
        }
        item {
            PreferenceCategory {
                SwitchPreference(
                    title = stringResource(R.string.ai_tagging_enabled),
                    summary = if (validated) null else stringResource(R.string.ai_tagging_enabled_summary),
                    value = settings.enabled,
                    enabled = validated && !localNetworkBlocked,
                    onValueChanged = viewModel::setEnabled,
                )
                TextPreference(
                    title = stringResource(R.string.ai_tagging_base_url),
                    summary = settings.baseUrl.ifBlank {
                        stringResource(R.string.ai_tagging_base_url_summary)
                    },
                    value = settings.baseUrl,
                    onValueChanged = viewModel::setBaseUrl,
                )
                TextPreference(
                    title = stringResource(R.string.ai_tagging_model),
                    value = settings.model,
                    onValueChanged = viewModel::setModel,
                )
                ApiKeyPreference(
                    value = apiKey,
                    onValueChanged = viewModel::setApiKey,
                )
                Preference(
                    title = { Text(stringResource(R.string.ai_tagging_test_connection)) },
                    summary = { Text(testSummary(testState)) },
                    enabled = testState !is ConnectionTestState.Testing && !localNetworkBlocked,
                    onClick = { viewModel.testConnection() },
                    controls = {
                        if (testState is ConnectionTestState.Testing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                    },
                )
            }
        }

        val models = (testState as? ConnectionTestState.Success)?.models.orEmpty()
        if (models.isNotEmpty()) {
            item {
                PreferenceCategory {
                    for (model in models.take(MAX_LISTED_MODELS)) {
                        Preference(
                            title = { Text(model) },
                            summary = {
                                if (model == settings.model) {
                                    Text(stringResource(R.string.ai_tagging_model_selected))
                                }
                            },
                            onClick = { viewModel.selectModel(model) },
                            controls = {
                                if (model == settings.model) {
                                    Icon(
                                        painterResource(R.drawable.check_24px),
                                        contentDescription = null,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }

        item {
            PreferenceCategory {
                SwitchPreference(
                    title = stringResource(R.string.ai_tagging_allow_new_tags),
                    summary = stringResource(R.string.ai_tagging_allow_new_tags_summary),
                    value = settings.allowNewTags,
                    onValueChanged = viewModel::setAllowNewTags,
                )
                SwitchPreference(
                    title = stringResource(R.string.ai_tagging_protect_manual_tags),
                    summary = stringResource(R.string.ai_tagging_protect_manual_tags_summary),
                    value = settings.protectManualTags,
                    onValueChanged = viewModel::setProtectManualTags,
                )
                SwitchPreference(
                    title = stringResource(R.string.ai_tagging_composite_tags),
                    summary = stringResource(R.string.ai_tagging_composite_tags_summary),
                    value = settings.compositeTags,
                    onValueChanged = viewModel::setCompositeTags,
                )
                ListPreference(
                    title = stringResource(R.string.ai_tagging_max_tags),
                    items = listOf("1" to 1, "2" to 2, "3" to 3, "5" to 5),
                    value = settings.maxTags,
                    onValueChanged = viewModel::setMaxTags,
                )
                SwitchPreference(
                    title = stringResource(R.string.ai_tagging_include_store_link),
                    summary = stringResource(R.string.ai_tagging_include_store_link_summary),
                    value = settings.includeStoreLink,
                    onValueChanged = viewModel::setIncludeStoreLink,
                )
            }
        }

        if (!settings.protectManualTags && !settings.compositeTags) {
            item {
                SmallMessage(
                    icon = R.drawable.warning_24px,
                    text = stringResource(R.string.ai_tagging_overwrite_warning),
                )
            }
        }

        item {
            PreferenceCategory {
                ListPreference(
                    title = stringResource(R.string.ai_tagging_request_timeout),
                    summary = stringResource(
                        R.string.ai_tagging_request_timeout_summary
                    ) + " (" + stringResource(
                        R.string.ai_tagging_seconds,
                        settings.requestTimeoutSeconds
                    ) + ")",
                    items = listOf(
                        stringResource(R.string.ai_tagging_seconds, 60) to 60,
                        stringResource(R.string.ai_tagging_seconds, 120) to 120,
                        stringResource(R.string.ai_tagging_seconds, 180) to 180,
                        stringResource(R.string.ai_tagging_seconds, 300) to 300,
                    ),
                    value = settings.requestTimeoutSeconds,
                    onValueChanged = viewModel::setRequestTimeoutSeconds,
                )
                ListPreference(
                    title = stringResource(R.string.ai_tagging_batch_size),
                    summary = stringResource(R.string.ai_tagging_batch_size_summary),
                    items = listOf("10" to 10, "20" to 20, "50" to 50),
                    value = settings.batchSize,
                    onValueChanged = viewModel::setBatchSize,
                )
                SwitchPreference(
                    title = stringResource(R.string.ai_tagging_run_on_install),
                    summary = stringResource(R.string.ai_tagging_run_on_install_summary),
                    value = settings.runOnInstall,
                    onValueChanged = viewModel::setRunOnInstall,
                )
                ListPreference(
                    title = stringResource(R.string.ai_tagging_install_delay),
                    summary = stringResource(R.string.ai_tagging_install_delay_summary),
                    items = listOf(
                        stringResource(R.string.ai_tagging_minutes, 1) to 60,
                        stringResource(R.string.ai_tagging_minutes, 2) to 120,
                        stringResource(R.string.ai_tagging_minutes, 5) to 300,
                        stringResource(R.string.ai_tagging_minutes, 15) to 900,
                    ),
                    value = settings.installDelaySeconds,
                    onValueChanged = viewModel::setInstallDelaySeconds,
                )
                SwitchPreference(
                    title = stringResource(R.string.ai_tagging_allow_insecure_tls),
                    summary = stringResource(R.string.ai_tagging_allow_insecure_tls_summary),
                    value = settings.allowInsecureTls,
                    onValueChanged = viewModel::setAllowInsecureTls,
                )
            }
        }

        if (settings.allowInsecureTls) {
            item {
                SmallMessage(
                    icon = R.drawable.warning_24px,
                    text = stringResource(R.string.ai_tagging_allow_insecure_tls_warning),
                )
            }
        }

        item {
            PreferenceCategory {
                Preference(
                    title = { Text(stringResource(R.string.ai_tagging_run)) },
                    summary = { Text(stringResource(R.string.ai_tagging_run_summary)) },
                    icon = {
                        Icon(
                            painterResource(R.drawable.auto_awesome_24dp),
                            contentDescription = null,
                        )
                    },
                    enabled = validated && settings.enabled && !localNetworkBlocked,
                    onClick = {
                        viewModel.dismissRunResult()
                        viewModel.loadPreview()
                        showRunDialog = true
                    },
                )
                Preference(
                    title = { Text(lastRunSummary(settings.lastRunAt, settings.lastRunTagged, settings.lastRunTotal)) },
                )
                Preference(
                    title = { Text(stringResource(R.string.ai_tagging_remove_ai_tags)) },
                    summary = { Text(stringResource(R.string.ai_tagging_remove_ai_tags_summary)) },
                    icon = {
                        Icon(
                            painterResource(R.drawable.delete_24px),
                            contentDescription = null,
                        )
                    },
                    onClick = { showRemoveConfirmation = true },
                )
            }
        }
    }

    if (showRunDialog) {
        RunDialog(
            preview = preview,
            runState = runState,
            allowNewTags = settings.allowNewTags,
            canRun = validated && settings.enabled && !localNetworkBlocked,
            requestTimeoutSeconds = settings.requestTimeoutSeconds,
            onStart = viewModel::startRun,
            onCancelRun = viewModel::cancelRun,
            onEnableNewTags = {
                viewModel.setAllowNewTags(true)
                viewModel.loadPreview()
            },
            onDismiss = {
                showRunDialog = false
                viewModel.dismissRunResult()
            },
        )
    }

    if (showRemoveConfirmation) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirmation = false },
            title = { Text(stringResource(R.string.ai_tagging_remove_ai_tags)) },
            text = { Text(stringResource(R.string.ai_tagging_remove_ai_tags_summary)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeAllAiTags()
                    showRemoveConfirmation = false
                }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirmation = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

private const val MAX_LISTED_MODELS = 20

@Composable
private fun testSummary(state: ConnectionTestState): String = when (state) {
    is ConnectionTestState.Idle -> stringResource(R.string.ai_tagging_test_connection_summary)
    is ConnectionTestState.Testing -> stringResource(R.string.ai_tagging_testing)
    is ConnectionTestState.Success -> if (state.models.isEmpty()) {
        stringResource(R.string.ai_tagging_test_success_no_models)
    } else {
        stringResource(R.string.ai_tagging_test_success)
    }

    is ConnectionTestState.Failure -> state.failure.text()
}

@Composable
private fun lastRunSummary(lastRunAt: Long, tagged: Int, total: Int): String {
    if (lastRunAt <= 0L) {
        return stringResource(R.string.ai_tagging_last_run_none)
    }
    val date = remember(lastRunAt) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(lastRunAt))
    }
    return stringResource(R.string.ai_tagging_last_run, date) + "\n" +
            stringResource(R.string.ai_tagging_last_run_result, tagged, total)
}

@Composable
private fun ApiKeyPreference(value: String, onValueChanged: (String) -> Unit) {
    var showDialog by remember { mutableStateOf(false) }

    Preference(
        title = { Text(stringResource(R.string.ai_tagging_api_key)) },
        summary = {
            Text(
                if (value.isBlank()) {
                    stringResource(R.string.ai_tagging_api_key_optional)
                } else {
                    stringResource(R.string.ai_tagging_api_key_set)
                }
            )
        },
        onClick = { showDialog = true },
    )

    if (showDialog) {
        var text by remember { mutableStateOf(value) }
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.ai_tagging_api_key)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onValueChanged(text)
                    showDialog = false
                }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun RunDialog(
    preview: AiTaggingPreview?,
    runState: AiTaggingRunState,
    allowNewTags: Boolean,
    canRun: Boolean,
    requestTimeoutSeconds: Int,
    onStart: () -> Unit,
    onCancelRun: () -> Unit,
    onEnableNewTags: () -> Unit,
    onDismiss: () -> Unit,
) {
    val running = runState is AiTaggingRunState.Running
    val finished = runState as? AiTaggingRunState.Finished
    val canStart = canRun && preview != null && preview.eligible > 0 &&
            (preview.hasTags || allowNewTags)

    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text(stringResource(R.string.ai_tagging_run_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (runState) {
                    is AiTaggingRunState.Idle -> PreviewContent(
                        preview = preview,
                        allowNewTags = allowNewTags,
                        onEnableNewTags = onEnableNewTags,
                    )

                    is AiTaggingRunState.Running -> RunningContent(
                        progress = runState.progress,
                        requestTimeoutSeconds = requestTimeoutSeconds,
                    )

                    is AiTaggingRunState.Finished -> FinishedContent(result = runState.result)
                }
            }
        },
        confirmButton = {
            when {
                running -> Unit
                finished != null -> TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.ai_tagging_run_done))
                }

                else -> TextButton(onClick = onStart, enabled = canStart) {
                    Text(stringResource(R.string.ai_tagging_run_start))
                }
            }
        },
        dismissButton = {
            if (running) {
                TextButton(onClick = onCancelRun) {
                    Text(stringResource(R.string.ai_tagging_run_cancel_run))
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.ai_tagging_run_cancel))
                }
            }
        },
    )
}

@Composable
private fun PreviewContent(
    preview: AiTaggingPreview?,
    allowNewTags: Boolean,
    onEnableNewTags: () -> Unit,
) {
    if (preview == null) {
        Text(stringResource(R.string.ai_tagging_run_loading))
        CircularProgressIndicator(modifier = Modifier.size(24.dp))
    } else {
        if (!preview.hasTags && !allowNewTags) {
            Text(stringResource(R.string.ai_tagging_no_tags_message))
            TextButton(onClick = onEnableNewTags) {
                Text(stringResource(R.string.ai_tagging_no_tags_enable))
            }
        }

        Text(stringResource(R.string.ai_tagging_run_eligible_summary, preview.eligible, preview.totalApps))
        if (preview.replace > 0) {
            Text(stringResource(R.string.ai_tagging_run_replace_summary, preview.replace))
        }
        if (preview.eligible == 0) {
            Text(stringResource(R.string.ai_tagging_run_none_eligible))
        }
    }
}

@Composable
private fun RunningContent(progress: AiTaggingProgress, requestTimeoutSeconds: Int) {
    Text(
        stringResource(
            R.string.ai_tagging_run_progress,
            progress.processed,
            progress.total,
        )
    )
    Text(stringResource(R.string.ai_tagging_run_tagged, progress.tagged))
    LinearProgressIndicator(
        progress = {
            if (progress.total == 0) 0f
            else progress.processed.toFloat() / progress.total
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
    if (progress.phase == AiTaggingPhase.WaitingForModel) {
        Text(stringResource(R.string.ai_tagging_run_waiting, requestTimeoutSeconds))
    }
    progress.currentAppLabel?.let {
        Text(it)
    }
}

@Composable
private fun FinishedContent(result: AiTaggingResult) {
    if (result.cancelled) {
        Text(stringResource(R.string.ai_tagging_result_cancelled))
    }
    result.failure?.let {
        Text(it.text())
    }
    Text(stringResource(R.string.ai_tagging_result_summary, result.tagged, result.total))
    if (result.noMatch > 0) {
        Text(stringResource(R.string.ai_tagging_result_no_match, result.noMatch))
    }
    if (result.failed > 0) {
        Text(stringResource(R.string.ai_tagging_result_failed, result.failed))
    }
}

@Composable
internal fun AiTaggingFailure.text(): String = when (this) {
    is AiTaggingFailure.Disabled -> stringResource(R.string.ai_tagging_error_disabled)
    is AiTaggingFailure.NotConfigured -> stringResource(R.string.ai_tagging_error_not_configured)
    is AiTaggingFailure.NotValidated -> stringResource(R.string.ai_tagging_error_not_validated)
    is AiTaggingFailure.NoTagsAvailable -> stringResource(R.string.ai_tagging_error_no_tags)
    is AiTaggingFailure.Unauthorized -> stringResource(R.string.ai_tagging_error_unauthorized)
    is AiTaggingFailure.ModelNotFound -> stringResource(
        R.string.ai_tagging_error_model_not_found,
        model,
    )

    is AiTaggingFailure.Tls -> stringResource(R.string.ai_tagging_error_tls)
    is AiTaggingFailure.Timeout -> stringResource(R.string.ai_tagging_error_timeout)
    is AiTaggingFailure.Network -> stringResource(R.string.ai_tagging_error_network)
    is AiTaggingFailure.LocalNetworkPermission ->
        stringResource(R.string.ai_tagging_error_local_network)
    is AiTaggingFailure.RateLimited -> stringResource(R.string.ai_tagging_error_rate_limited)
    is AiTaggingFailure.Server -> stringResource(R.string.ai_tagging_error_server, status)
    is AiTaggingFailure.BadRequest -> stringResource(R.string.ai_tagging_error_bad_request)
    is AiTaggingFailure.InvalidResponse -> stringResource(R.string.ai_tagging_error_invalid_response)
    is AiTaggingFailure.Unexpected -> stringResource(R.string.ai_tagging_error_unexpected)
}
