package org.lineageos.pctaskmanager.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.Reading
import org.lineageos.pctaskmanager.core.ChartScale
import org.lineageos.pctaskmanager.core.MemoryBar

const val HISTORY_CAPACITY = 60
val AXIS_STEPS = listOf(100, 50, 0)

/** The summary on top: CPU usage with its trend, memory and swap with their bars, and how many tasks run. */
@Composable
fun SummaryStats(reading: Reading) {
    val formats = rememberFormats()
    val colors = MaterialTheme.colorScheme
    val state = reading.state
    val cpu = animateNumber(state.cpuUsage.totalPercent.toFloat())
    val totals = state.cpuHistory.map { it.userPercent + it.systemPercent }
    StatGrid(
        listOf<@Composable (Modifier) -> Unit>(
            { modifier ->
                StatCard(stringResource(R.string.column_cpu), formats.formatPercent(cpu.toDouble()), Icons.Outlined.DeveloperBoard, Accent.PRIMARY, modifier) {
                    Sparkline(buildUnitPoints(totals), colors.primary)
                }
            },
            { modifier -> MemoryStat(R.string.memory_title, state.memory, Icons.Outlined.Memory, Accent.SECONDARY, colors.secondary, modifier) },
            { modifier -> MemoryStat(R.string.swap_title, state.swap, Icons.Outlined.SwapHoriz, Accent.TERTIARY, colors.tertiary, modifier) },
            { modifier -> StatCard(stringResource(R.string.processes_title), state.apps.size.toString(), Icons.Outlined.Apps, Accent.NEUTRAL, modifier) },
        ),
    )
}

@Composable
private fun MemoryStat(label: Int, bar: MemoryBar, icon: ImageVector, accent: Accent, color: Color, modifier: Modifier) {
    val formats = rememberFormats()
    StatCard(
        stringResource(label),
        formats.formatMemory(bar.usedKb),
        icon,
        accent,
        modifier,
        caption = stringResource(R.string.of_total, formats.formatMemory(bar.totalKb)),
    ) { UsagePill(bar.usedFraction.toFloat(), color = color, height = 8.dp) }
}

/** The used amount of the total, a bar of the segments and a legend line per segment. The last one is the free part. */
@Composable
fun MemoryBreakdown(bar: MemoryBar, labels: List<Int>, colors: List<Color>, modifier: Modifier = Modifier) {
    val formats = rememberFormats()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(formats.formatMemory(bar.usedKb), style = MaterialTheme.typography.headlineSmall.tabular(), fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.of_total, formats.formatMemory(bar.totalKb)),
                Modifier.padding(bottom = 3.dp),
                style = MaterialTheme.typography.bodyMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SegmentedPill(bar.segmentsKb.dropLast(1).map { bar.fractionOf(it).toFloat() }, colors)
        labels.zip(bar.segmentsKb).zip(colors).forEach { (labelAndKb, color) ->
            LegendLine(stringResource(labelAndKb.first), formats.formatMemory(labelAndKb.second), color)
        }
    }
}

/** A colored dot and a name, the value right aligned. */
@Composable
private fun LegendLine(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium.tabular(), fontWeight = FontWeight.Medium)
    }
}

/** Percent values as chart points, newest on the right. */
fun buildUnitPoints(values: List<Double>): List<Offset> =
    ChartScale(HISTORY_CAPACITY, maxValue = 100.0).buildPoints(values).map { Offset(it.x, it.y) }

/** Rate values as chart points on a scale that tops at [ceiling], newest on the right. */
fun buildRatePoints(values: List<Double>, ceiling: Double): List<Offset> =
    ChartScale(HISTORY_CAPACITY, maxValue = ceiling).buildPoints(values).map { Offset(it.x, it.y) }
