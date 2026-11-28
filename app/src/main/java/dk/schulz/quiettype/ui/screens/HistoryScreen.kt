package dk.schulz.quiettype.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dk.schulz.quiettype.R
import dk.schulz.quiettype.history.DictationHistoryEntry
import dk.schulz.quiettype.ui.components.SettingsSectionCard
import dk.schulz.quiettype.ui.components.StatusCard
import java.text.DateFormat
import java.util.Date

@Composable
internal fun QuietTypeHistoryScreen(
    historyEntries: List<DictationHistoryEntry>,
    historyEnabled: Boolean,
    onCopyHistoryEntry: (DictationHistoryEntry) -> Unit,
    onDeleteHistoryEntry: (String) -> Unit,
    onClearHistory: () -> Unit,
    onEnableHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.history_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        SettingsSectionCard(title = stringResource(R.string.history_privacy_title)) {
            Text(
                text = stringResource(
                    if (historyEnabled) R.string.history_privacy_on else R.string.history_privacy_off,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!historyEnabled) {
                Button(onClick = onEnableHistory, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.history_enable))
                }
            }
        }
        if (historyEntries.isEmpty()) {
            StatusCard(
                title = stringResource(R.string.history_empty_title),
                body = stringResource(
                    if (historyEnabled) R.string.history_empty_on else R.string.history_empty_off,
                ),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(onClick = onClearHistory) { Text(stringResource(R.string.history_clear_all)) }
            }
            historyEntries.forEach { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = formatHistoryTimestamp(entry.createdAtEpochMillis),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = entry.text,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onCopyHistoryEntry(entry) },
                                modifier = Modifier.weight(1f),
                            ) { Text(stringResource(R.string.copy)) }
                            OutlinedButton(
                                onClick = { onDeleteHistoryEntry(entry.id) },
                                modifier = Modifier.weight(1f),
                            ) { Text(stringResource(R.string.delete)) }
                        }
                    }
                }
            }
        }
    }
}

private fun formatHistoryTimestamp(epochMillis: Long): String = DateFormat.getDateTimeInstance(
    DateFormat.MEDIUM,
    DateFormat.SHORT,
).format(Date(epochMillis))
