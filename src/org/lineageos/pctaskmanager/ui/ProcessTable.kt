package org.lineageos.pctaskmanager.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.core.Formats
import org.lineageos.pctaskmanager.core.SortDirection
import org.lineageos.pctaskmanager.core.SortField
import org.lineageos.pctaskmanager.core.SortOrder
import org.lineageos.pctaskmanager.core.TableRow

/** The number columns, in screen order, with their header and how a row's value is written. */
private class ValueColumn(val field: SortField, val label: Int, val format: Formats.(TableRow, Long) -> String)

private val VALUE_COLUMNS = listOf(
    ValueColumn(SortField.CPU, R.string.column_cpu) { row, _ -> formatPercent(row.cpuPercent) },
    ValueColumn(SortField.MEMORY, R.string.column_memory) { row, _ -> formatMemory(row.memoryKb) },
    ValueColumn(SortField.DISK, R.string.column_disk) { row, _ -> formatRate(row.diskBytesPerSecond.toDouble()) },
    ValueColumn(SortField.NETWORK, R.string.column_network) { row, _ -> formatRate(row.networkBytesPerSecond.toDouble()) },
    ValueColumn(SortField.CPU_TIME, R.string.column_cpu_time) { row, hz -> formatCpuTime(row.cpuTicks, hz) },
)


private val VALUE_WIDTH = 104.dp
private val ICON_SIZE = 36.dp

/** The table's title row: its icon tile, its name and how many rows it has. The card starts here. */
fun LazyListScope.tableTitle(title: String, icon: ImageVector, count: Int) {
    item(contentType = "table-title") {
        CardSegment(isFirst = true, isLast = false) {
            CardHeader(
                title,
                Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
                icon = icon,
                accent = Accent.SECONDARY,
                actions = { CountBadge(count) },
            )
        }
    }
}

/** The column header, kept on top while the rows scroll under it. Each column sorts the table. */
fun LazyListScope.tableHeader(nameLabel: String, order: SortOrder, onHeaderClick: (SortField) -> Unit) {
    stickyHeader(key = "table-header", contentType = "table-header") {
        CardSegment(isFirst = false, isLast = false) { TableHeaderRow(nameLabel, order, onHeaderClick) }
    }
}

@Composable
fun CountBadge(count: Int) {
    Text(
        count.toString(),
        Modifier.clip(PILL_SHAPE).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 10.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelLarge.tabular(),
        color = MaterialTheme.colorScheme.onSecondaryContainer,
    )
}

@Composable
private fun TableHeaderRow(nameLabel: String, order: SortOrder, onHeaderClick: (SortField) -> Unit) {
    Column {
        // The same paddings and spacing as a row's, so each title sits over its column; a cell's own padding is
        // taken off the icon's room.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ROW_SPACING),
        ) {
            Spacer(Modifier.width(ICON_SIZE - 8.dp))
            HeaderCell(nameLabel, SortField.NAME, order, onHeaderClick, Modifier.weight(1f), Arrangement.Start)
            VALUE_COLUMNS.forEach { column ->
                HeaderCell(stringResource(column.label), column.field, order, onHeaderClick, Modifier.width(VALUE_WIDTH), Arrangement.End)
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun HeaderCell(text: String, field: SortField, order: SortOrder, onClick: (SortField) -> Unit, modifier: Modifier, arrangement: Arrangement.Horizontal) {
    HeaderButton(text, order.direction.takeIf { order.field == field }, { onClick(field) }, modifier, arrangement)
}

/** A line that names a group of rows inside the table's card, with how many it holds. */
@Composable
fun GroupLabel(title: String, count: Int) {
    CardSegment(isFirst = false, isLast = false) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 14.dp, end = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Text("($count)", style = MaterialTheme.typography.titleSmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * One row: the app's icon (or the name's letter), the name with an optional second line, then the number columns.
 * The CPU column has a small bar under the number.
 */
@Composable
fun TableRowContent(name: String, detail: String?, row: TableRow, ticksPerSecond: Long, icon: Bitmap?, onClick: (() -> Unit)? = null) {
    val formats = rememberFormats()
    val image = remember(icon) { icon?.asImageBitmap() }
    HoverRow(onClick = onClick) {
        AppAvatar(image, name, ICON_SIZE)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(Modifier.width(VALUE_WIDTH).padding(horizontal = 8.dp), horizontalAlignment = Alignment.End) {
            ValueText(VALUE_COLUMNS[0].format(formats, row, ticksPerSecond))
            UsagePill((row.cpuPercent / 100).toFloat(), Modifier.padding(top = 4.dp), height = 4.dp)
        }
        VALUE_COLUMNS.drop(1).forEach { column ->
            ValueText(column.format(formats, row, ticksPerSecond), Modifier.width(VALUE_WIDTH).padding(horizontal = 8.dp))
        }
    }
}

@Composable
private fun ValueText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium.tabular(), textAlign = TextAlign.End, maxLines = 1)
}
