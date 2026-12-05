package org.lineageos.pctaskmanager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.WakelockRow
import org.lineageos.pctaskmanager.core.WakelockSource

private val SOURCE_TEXTS = mapOf(WakelockSource.FRAMEWORK to R.string.wakelock_source_system, WakelockSource.KERNEL to R.string.wakelock_source_kernel)

/** What keeps the PC awake right now: the name, who holds it and for how long. Empty when nothing does. */
fun LazyListScope.wakelockSection(wakelocks: List<WakelockRow>) {
    item { WakelockTitle() }
    if (wakelocks.isEmpty()) {
        item { GroupRow(0, 1) { WakelockMessage(stringResource(R.string.wakelocks_none)) } }
        return
    }
    itemsIndexed(wakelocks, key = { index, row -> "${row.wakelock.source}:${row.wakelock.name}:$index" }) { index, row ->
        GroupRow(index, wakelocks.size) { WakelockLine(row) }
    }
}

@Composable
private fun WakelockTitle() = SubTitle(stringResource(R.string.wakelocks_title))

@Composable
private fun WakelockMessage(text: String) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(24.dp))
        Text(text, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WakelockLine(row: WakelockRow) {
    val formats = rememberFormats()
    val source = stringResource(SOURCE_TEXTS.getValue(row.wakelock.source))
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(row.wakelock.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(
                listOfNotNull(row.owner, source).joinToString(", "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(formats.formatActiveTime(row.wakelock.activeMillis), style = MaterialTheme.typography.bodyMedium)
    }
}
