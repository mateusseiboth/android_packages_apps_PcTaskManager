package org.lineageos.pctaskmanager.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

// A group is a stack of rows 2dp apart: the group's outer corners are round, the inner ones nearly square.
private val OUTER = 20.dp
private val INNER = 4.dp
val GROUP_SPACING = 2.dp

/** The shape of row [index] of [count] in a group. */
fun buildGroupShape(index: Int, count: Int): RoundedCornerShape {
    val top = OUTER.takeIf { index == 0 } ?: INNER
    val bottom = OUTER.takeIf { index == count - 1 } ?: INNER
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
fun SurfaceGroup(modifier: Modifier = Modifier, rows: List<@Composable ColumnScope.() -> Unit>) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(GROUP_SPACING)) {
        rows.forEachIndexed { index, row -> GroupRow(index, rows.size, content = row) }
    }
}

@Composable
fun GroupRow(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(buildGroupShape(index, count))
            .background(MaterialTheme.colorScheme.surfaceBright),
        content = content,
    )
}

@Composable
fun SubTitle(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, end = 8.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleMedium,
    )
}
