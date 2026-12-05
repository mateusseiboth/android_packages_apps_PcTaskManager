package org.lineageos.pctaskmanager.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    ValueColumn(SortField.CPU_TIME, R.string.column_cpu_time) { row, hz -> formatCpuTime(row.cpuTicks, hz) },
)

private val DIRECTION_TEXTS = mapOf(SortDirection.ASCENDING to R.string.sort_ascending, SortDirection.DESCENDING to R.string.sort_descending)
private val DIRECTION_ICONS = mapOf(SortDirection.ASCENDING to Icons.Filled.ArrowUpward, SortDirection.DESCENDING to Icons.Filled.ArrowDownward)

private val VALUE_WIDTH = 132.dp
val ROW_MIN_HEIGHT = 68.dp

/** The header: the name column and the number columns, each one sorts the table. */
@Composable
fun TableHeaderRow(nameLabel: String, order: SortOrder, onHeaderClick: (SortField) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        HeaderCell(nameLabel, SortField.NAME, order, onHeaderClick, Modifier.weight(1f), TextAlign.Start)
        VALUE_COLUMNS.forEach { column ->
            HeaderCell(stringResource(column.label), column.field, order, onHeaderClick, Modifier.width(VALUE_WIDTH), TextAlign.End)
        }
    }
}

@Composable
private fun HeaderCell(text: String, field: SortField, order: SortOrder, onClick: (SortField) -> Unit, modifier: Modifier, align: TextAlign) {
    Row(modifier.clickable { onClick(field) }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = align,
        )
        SortArrow(order.direction.takeIf { order.field == field })
    }
}

@Composable
private fun SortArrow(direction: SortDirection?) {
    val shown = direction ?: return
    val description = stringResource(R.string.sort_direction, stringResource(DIRECTION_TEXTS.getValue(shown)))
    Icon(DIRECTION_ICONS.getValue(shown), contentDescription = null, modifier = Modifier.size(24.dp).semantics { contentDescription = description })
}

/** One row: icon, name, then the number columns. */
@Composable
fun TableRowContent(name: String, row: TableRow, ticksPerSecond: Long, icon: Bitmap?, onClick: (() -> Unit)? = null) {
    val clickable = onClick?.let { Modifier.clickable(onClick = it) } ?: Modifier
    val formats = rememberFormats()
    Row(
        Modifier.fillMaxWidth().heightIn(min = ROW_MIN_HEIGHT).then(clickable).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Text(name, Modifier.weight(1f).padding(start = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        VALUE_COLUMNS.forEach { column -> ValueCell(column.format(formats, row, ticksPerSecond)) }
    }
}

@Composable
private fun RowScope.ValueCell(text: String) {
    Text(text, Modifier.width(VALUE_WIDTH).padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
}

/** The app's icon, or a chip for processes that belong to no app. */
@Composable
fun RowIcon(icon: Bitmap?) {
    val modifier = Modifier.size(40.dp).padding(8.dp)
    icon?.let { Image(it.asImageBitmap(), contentDescription = null, modifier = modifier) }
        ?: Icon(Icons.Outlined.Memory, contentDescription = null, modifier = modifier, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}
