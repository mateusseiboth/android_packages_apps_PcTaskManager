package org.lineageos.pctaskmanager.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.WakelockRow
import org.lineageos.pctaskmanager.core.WakelockSource

private val SOURCE_TEXTS = mapOf(WakelockSource.FRAMEWORK to R.string.wakelock_source_system, WakelockSource.KERNEL to R.string.wakelock_source_kernel)
private val SOURCE_ICONS = mapOf(WakelockSource.FRAMEWORK to Icons.Outlined.Bolt, WakelockSource.KERNEL to Icons.Outlined.Memory)

/** What keeps the PC awake right now: the name, who holds it and for how long. Empty when nothing does. */
fun LazyListScope.wakelockSection(wakelocks: List<WakelockRow>) {
    item(contentType = "wakelock-title") {
        CardSegment(isFirst = true, isLast = false) {
            CardHeader(
                stringResource(R.string.wakelocks_title),
                Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
                icon = Icons.Outlined.Bedtime,
                accent = Accent.TERTIARY,
                actions = { CountBadge(wakelocks.size) },
            )
        }
    }
    if (wakelocks.isEmpty()) {
        item(contentType = "wakelock-empty") {
            CardSegment(isFirst = false, isLast = true) {
                EmptyState(Icons.Outlined.Bedtime, stringResource(R.string.wakelocks_none), accent = Accent.TERTIARY, isCompact = true)
            }
        }
        return
    }
    itemsIndexed(wakelocks, key = { index, row -> "${row.wakelock.source}:${row.wakelock.name}:$index" }) { index, row ->
        CardSegment(isFirst = false, isLast = index == wakelocks.lastIndex) { WakelockLine(row) }
    }
}

@Composable
private fun WakelockLine(row: WakelockRow) {
    val formats = rememberFormats()
    val source = stringResource(SOURCE_TEXTS.getValue(row.wakelock.source))
    HoverRow {
        IconTile(SOURCE_ICONS.getValue(row.wakelock.source), Accent.TERTIARY, size = 36.dp, shape = RoundedCornerShape(10.dp))
        Column(Modifier.weight(1f)) {
            Text(row.wakelock.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                listOfNotNull(row.owner, source).joinToString(", "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(formats.formatActiveTime(row.wakelock.activeMillis), style = MaterialTheme.typography.bodyMedium.tabular())
    }
}
