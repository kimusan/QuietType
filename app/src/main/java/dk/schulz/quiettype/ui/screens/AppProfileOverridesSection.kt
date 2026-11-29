package dk.schulz.quiettype.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dk.schulz.quiettype.R
import dk.schulz.quiettype.models.ModelCatalog
import dk.schulz.quiettype.settings.AppSettings
import dk.schulz.quiettype.ui.components.SettingsSectionCard

private data class AppPickerEntry(
    val label: String,
    val packageName: String,
)

/**
 * Per-app language profile defaults: each row assigns a language profile to
 * one app package. An assignment is consulted only when a dictation is
 * started from the floating overlay in that app — the global profile
 * selection is never changed automatically. The app picker lists launchable
 * apps via the manifest's narrow launcher-intent `<queries>` declaration (no
 * QUERY_ALL_PACKAGES); the list is built locally and never leaves the device.
 */
@Composable
internal fun AppProfileOverridesSection(
    appSettings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showAppPicker by remember { mutableStateOf(false) }
    var pendingApp by remember { mutableStateOf<AppPickerEntry?>(null) }

    SettingsSectionCard(title = stringResource(R.string.settings_app_profiles_title), modifier = modifier) {
        Text(
            text = stringResource(R.string.settings_app_profiles_body),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (appSettings.appProfileOverrides.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_app_profiles_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            appSettings.appProfileOverrides.forEach { (packageName, profileId) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appDisplayName(context, packageName),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = ModelCatalog.default().profileById(profileId)?.displayName
                                ?: stringResource(R.string.settings_app_profiles_unknown_profile),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { onSettingsChange(appSettings.withoutAppProfileOverride(packageName)) },
                    ) {
                        Text(stringResource(R.string.remove))
                    }
                }
            }
        }
        OutlinedButton(
            onClick = { showAppPicker = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.settings_app_profiles_add))
        }
    }

    if (showAppPicker) {
        val apps = remember(context) { launchableApps(context) }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text(stringResource(R.string.settings_app_profiles_pick_app)) },
            text = {
                if (apps.isEmpty()) {
                    Text(stringResource(R.string.settings_app_profiles_no_apps))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 384.dp)) {
                        items(apps, key = { it.packageName }) { app ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        pendingApp = app
                                        showAppPicker = false
                                    }
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAppPicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    pendingApp?.let { app ->
        AlertDialog(
            onDismissRequest = { pendingApp = null },
            title = { Text(stringResource(R.string.settings_app_profiles_pick_profile, app.label)) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 384.dp)) {
                    items(ModelCatalog.default().languageProfiles, key = { it.id }) { profile ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSettingsChange(appSettings.withAppProfileOverride(app.packageName, profile.id))
                                    pendingApp = null
                                }
                                .padding(vertical = 8.dp),
                        ) {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = profile.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingApp = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

/** Launchable apps visible through the manifest's launcher-intent query. */
private fun launchableApps(context: Context): List<AppPickerEntry> =
    runCatching {
        context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            0,
        )
    }.getOrDefault(emptyList())
        .mapNotNull { info ->
            val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
            if (packageName == context.packageName) return@mapNotNull null
            val label = runCatching { info.loadLabel(context.packageManager).toString() }
                .getOrDefault(packageName)
            AppPickerEntry(label, packageName)
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }

/**
 * The app's display label, falling back to the raw package name when the app
 * is not visible to us or no longer installed (an override may outlive its
 * app — the row must still render so it can be removed).
 */
private fun appDisplayName(context: Context, packageName: String): String {
    val packageManager = context.packageManager
    return runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getApplicationInfo(packageName, 0)
        }
        info.loadLabel(packageManager).toString()
    }.getOrDefault(packageName)
}
