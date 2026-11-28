package dk.schulz.quiettype.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dk.schulz.quiettype.BuildConfig
import dk.schulz.quiettype.R
import dk.schulz.quiettype.ui.components.SettingsSectionCard

@Composable
internal fun QuietTypeAboutScreen(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SettingsSectionCard(title = stringResource(R.string.about_what_title)) {
            Text(
                text = stringResource(R.string.about_what_body),
                style = MaterialTheme.typography.bodyMedium,
            )
            AboutBullet(stringResource(R.string.about_bullet_show))
            AboutBullet(stringResource(R.string.about_bullet_local_asr))
            AboutBullet(stringResource(R.string.about_bullet_downloads))
        }

        SettingsSectionCard(title = stringResource(R.string.about_privacy_title)) {
            AboutBullet(stringResource(R.string.about_privacy_bullet_telemetry))
            AboutBullet(stringResource(R.string.about_privacy_bullet_foreground))
            AboutBullet(stringResource(R.string.about_privacy_bullet_storage))
        }

        SettingsSectionCard(title = stringResource(R.string.about_resources_title)) {
            AboutLink(
                icon = "⌂",
                label = stringResource(R.string.about_link_source),
                url = "https://github.com/kimusan/QuietType",
                onOpen = uriHandler::openUri,
            )
            AboutLink(
                icon = "🛡",
                label = stringResource(R.string.about_link_privacy),
                url = "https://github.com/kimusan/QuietType/blob/main/PRIVACY.md",
                onOpen = uriHandler::openUri,
            )
            AboutLink(
                icon = "⚖",
                label = stringResource(R.string.about_link_license),
                url = "https://github.com/kimusan/QuietType/blob/main/LICENSE",
                onOpen = uriHandler::openUri,
            )
            AboutLink(
                icon = "📄",
                label = stringResource(R.string.about_link_notices),
                url = "https://github.com/kimusan/QuietType/blob/main/THIRD_PARTY_NOTICES.md",
                onOpen = uriHandler::openUri,
            )
        }

        SettingsSectionCard(title = stringResource(R.string.about_version_title)) {
            Text(
                text = BuildConfig.VERSION_NAME,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.about_version_focus),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun AboutBullet(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text = "•", style = MaterialTheme.typography.bodyMedium)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun AboutLink(icon: String, label: String, url: String, onOpen: (String) -> Unit) {
    TextButton(onClick = { onOpen(url) }, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = icon, style = MaterialTheme.typography.titleMedium)
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                Text(url, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
