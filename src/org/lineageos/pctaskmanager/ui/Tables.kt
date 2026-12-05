package org.lineageos.pctaskmanager.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.core.SortDirection

// The tables of the pages other than Processes: a titled card, a sticky header and rows of text cells.

/** A column: [width] null makes it the flexible first column; [direction] is set on the column the rows are sorted by. */
data class TableColumn(val title: String, val width: Dp? = null, val direction: SortDirection? = null, val onClick: (() -> Unit)? = null)

/** What a row shows in one column: a text, an optional second line, an icon before it, or any [content]. */
data class Cell(
    val text: String = "",
    val detail: String? = null,
    val leading: (@Composable () -> Unit)? = null,
    val content: (@Composable () -> Unit)? = null,
)

data class DataRow(val key: Any, val cells: List<Cell>, val onClick: (() -> Unit)? = null)

private val CELL_PADDING = 8.dp

/** A table as lazy items: title card, sticky column header, rows, and a message when there are none. */
fun LazyListScope.dataTable(
    id: String,
    title: String,
    icon: ImageVector,
    columns: List<TableColumn>,
    rows: List<DataRow>,
    emptyText: String,
    subtitle: String? = null,
    accent: Accent = Accent.SECONDARY,
) {
    item(key = "$id-title", contentType = "table-title") {
        CardSegment(isFirst = true, isLast = false) {
            CardHeader(
                title,
                Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
                subtitle = subtitle,
                icon = icon,
                accent = accent,
                actions = { CountBadge(rows.size) },
            )
        }
    }
    stickyHeader(key = "$id-header", contentType = "table-header") {
        CardSegment(isFirst = false, isLast = false) { ColumnHeaderRow(columns) }
    }
    if (rows.isEmpty()) {
        item(key = "$id-empty", contentType = "table-empty") {
            CardSegment(isFirst = false, isLast = true) { EmptyState(icon, emptyText, accent = accent, isCompact = true) }
        }
        return
    }
    itemsIndexed(rows, key = { _, row -> "$id:${row.key}" }) { index, row ->
        CardSegment(isFirst = false, isLast = index == rows.lastIndex) { DataRowContent(columns, row) }
    }
}

@Composable
private fun ColumnHeaderRow(columns: List<TableColumn>) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ROW_SPACING),
        ) {
            columns.forEach { column ->
                HeaderButton(column.title, column.direction, column.onClick, columnModifier(column), arrangementOf(column))
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun RowScope.columnModifier(column: TableColumn): Modifier = column.width?.let { Modifier.width(it) } ?: Modifier.weight(1f)

private fun arrangementOf(column: TableColumn) = Arrangement.End.takeIf { column.width != null } ?: Arrangement.Start

/** A header title; it sorts when [onClick] is set, and shows the arrow of [direction] when it is the sorted one. */
@Composable
fun HeaderButton(text: String, direction: SortDirection?, onClick: (() -> Unit)?, modifier: Modifier, arrangement: Arrangement.Horizontal) {
    val color = MaterialTheme.colorScheme.primary.takeIf { direction != null } ?: MaterialTheme.colorScheme.onSurfaceVariant
    val click = onClick?.let { Modifier.clickable(onClick = it) } ?: Modifier
    Row(
        modifier.clip(PILL_SHAPE).then(click).padding(horizontal = CELL_PADDING, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = arrangement,
    ) {
        Text(
            text,
            Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold.takeIf { direction != null } ?: FontWeight.Medium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        direction?.let { SortIndicator(it) }
    }
}

@Composable
private fun SortIndicator(direction: SortDirection) {
    val icons = mapOf(SortDirection.ASCENDING to Icons.Filled.ArrowUpward, SortDirection.DESCENDING to Icons.Filled.ArrowDownward)
    val texts = mapOf(SortDirection.ASCENDING to R.string.sort_ascending, SortDirection.DESCENDING to R.string.sort_descending)
    Icon(
        icons.getValue(direction),
        contentDescription = stringResource(R.string.sort_direction, stringResource(texts.getValue(direction))),
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp).size(16.dp),
    )
}

@Composable
private fun DataRowContent(columns: List<TableColumn>, row: DataRow) {
    HoverRow(onClick = row.onClick) {
        columns.zip(row.cells).forEach { (column, cell) ->
            if (column.width == null) FirstCell(cell, Modifier.weight(1f)) else ValueCell(cell, Modifier.width(column.width))
        }
    }
}

@Composable
private fun FirstCell(cell: Cell, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ROW_SPACING)) {
        cell.leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(cell.text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            cell.detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ValueCell(cell: Cell, modifier: Modifier) {
    Row(modifier.padding(horizontal = CELL_PADDING), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        cell.content?.invoke() ?: Text(cell.text, style = MaterialTheme.typography.bodyMedium.tabular(), textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A line of small facts (label over value) that wraps to as many columns as fit. */
@Composable
fun FactGrid(facts: List<Pair<String, String>>, modifier: Modifier = Modifier, minWidth: Dp = 150.dp) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = (maxWidth / minWidth).toInt().coerceIn(1, facts.size.coerceAtLeast(1))
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            facts.chunked(columns).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    line.forEach { (label, value) -> Fact(label, value, Modifier.weight(1f)) }
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleMedium.tabular(), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The icon of an app before its name in a row; the first letter when the app has none. */
fun appLeading(icon: () -> android.graphics.Bitmap?, label: String): @Composable () -> Unit = {
    val image = androidx.compose.runtime.remember(label) { icon()?.asImageBitmap() }
    AppAvatar(image, label, 36.dp)
}

/** The title block of a tab page, with its icon tile. */
@Composable
fun TabHeader(title: String, subtitle: String?, icon: ImageVector) {
    PageHeader(title = title, subtitle = subtitle, leading = { IconTile(icon, Accent.PRIMARY, size = 56.dp) })
}
