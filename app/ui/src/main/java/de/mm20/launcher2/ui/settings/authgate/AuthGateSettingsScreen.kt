package de.mm20.launcher2.ui.settings.authgate

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.component.preferences.ListPreference
import de.mm20.launcher2.ui.component.preferences.Preference
import de.mm20.launcher2.ui.component.preferences.PreferenceCategory
import de.mm20.launcher2.ui.component.preferences.PreferenceScreen
import de.mm20.launcher2.ui.component.preferences.SwitchPreference
import kotlinx.serialization.Serializable

@Serializable
data object AuthGateSettingsRoute : NavKey

@Composable
fun AuthGateSettingsScreen() {
    val viewModel: AuthGateSettingsScreenVM = viewModel()

    val apps by viewModel.allApps.collectAsState()
    val authRequiredKeys by viewModel.authRequiredKeys.collectAsState()
    val gateHiddenItems by viewModel.gateHiddenItems.collectAsState()
    val gateLaunchEnabled by viewModel.gateLaunchEnabled.collectAsState()
    val sessionTimeout by viewModel.sessionTimeout.collectAsState()

    val context = LocalContext.current
    val density = LocalDensity.current

    var showSetupDialog by remember { mutableStateOf(false) }

    val requireDeviceSecure: (enabled: Boolean, onGranted: () -> Unit) -> Unit = { enabled, onGranted ->
        if (enabled && !viewModel.isDeviceSecure(context)) {
            showSetupDialog = true
        } else {
            onGranted()
        }
    }

    if (showSetupDialog) {
        AlertDialog(
            onDismissRequest = { showSetupDialog = false },
            title = {
                Text(stringResource(R.string.auth_setup_title))
            },
            text = {
                Text(stringResource(R.string.auth_setup_message))
            },
            confirmButton = {
                TextButton(onClick = {
                    showSetupDialog = false
                    context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                }) {
                    Text(stringResource(R.string.auth_setup_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSetupDialog = false }) {
                    Text(stringResource(R.string.auth_setup_cancel))
                }
            },
        )
    }

    PreferenceScreen(
        title = stringResource(R.string.preference_screen_security),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        item {
            PreferenceCategory {
                SwitchPreference(
                    title = stringResource(R.string.preference_auth_gate_hidden_items),
                    summary = stringResource(R.string.preference_auth_gate_hidden_items_summary),
                    value = gateHiddenItems,
                    onValueChanged = { enabled ->
                        requireDeviceSecure(enabled) { viewModel.setGateHiddenItems(enabled) }
                    },
                )
                SwitchPreference(
                    title = stringResource(R.string.preference_auth_gate_launch),
                    summary = stringResource(R.string.preference_auth_gate_launch_summary),
                    value = gateLaunchEnabled,
                    onValueChanged = { enabled ->
                        requireDeviceSecure(enabled) { viewModel.setGateLaunchEnabled(enabled) }
                    },
                )
                ListPreference(
                    title = stringResource(R.string.preference_auth_gate_session_timeout),
                    summary = stringResource(R.string.preference_auth_gate_session_timeout_summary),
                    items = listOf(
                        stringResource(R.string.auth_gate_session_timeout_every_time) to 0,
                        stringResource(R.string.auth_gate_session_timeout_1_minute) to 1,
                        stringResource(R.string.auth_gate_session_timeout_5_minutes) to 5,
                        stringResource(R.string.auth_gate_session_timeout_15_minutes) to 15,
                    ),
                    value = sessionTimeout,
                    onValueChanged = viewModel::setSessionTimeout,
                )
            }
        }
        item {
            PreferenceCategory(
                title = stringResource(R.string.auth_gate_apps),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.auth_gate_apps_summary,
                            apps.count { it.key in authRequiredKeys },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(apps, key = { it.key }) { app ->
            val icon by remember(app.key, density) {
                viewModel.getIcon(app, with(density) { 32.dp.roundToPx() })
            }.collectAsState(null)

            val authRequired = app.key in authRequiredKeys

            Preference(
                icon = {
                    ShapedLauncherIcon(
                        size = 32.dp,
                        icon = { icon },
                    )
                },
                title = app.label,
                summary = app.componentName.packageName,
                controls = {
                    Switch(
                        checked = authRequired,
                        onCheckedChange = { required ->
                            viewModel.setAuthRequired(app, required)
                        },
                    )
                },
            )
        }
    }
}
