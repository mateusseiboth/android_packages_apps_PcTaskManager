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

private const val HISTORY_CAPACITY = 60
private val WIDE_PANEL = 880.dp
private val AXIS_STEPS = listOf(100, 50, 0)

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

/** The CPU chart and the memory breakdown: side by side on a wide window, stacked on a narrow one. */
@Composable
fun ResourcePanel(reading: Reading) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < WIDE_PANEL) {
            return@BoxWithConstraints Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                CpuCard(reading, Modifier)
                MemoryCard(reading, Modifier)
            }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GAP)) {
            CpuCard(reading, Modifier.weight(1.6f).fillMaxHeight())
            MemoryCard(reading, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun CpuCard(reading: Reading, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val formats = rememberFormats()
    val state = reading.state
    val user = animateNumber(state.cpuUsage.userPercent.toFloat())
    val system = animateNumber(state.cpuUsage.systemPercent.toFloat())
    ContentCard(modifier, title = stringResource(R.string.column_cpu), subtitle = stringResource(R.string.cpu_model_threads, reading.cpuModel.name, reading.cpuModel.threads), icon = Icons.Outlined.DeveloperBoard) {
        AreaChart(
            listOf(
                UnitSeries(buildUnitPoints(state.cpuHistory.map { it.userPercent }), colors.primary),
                UnitSeries(buildUnitPoints(state.cpuHistory.map { it.systemPercent }), colors.tertiary),
            ),
            axisLabels = AXIS_STEPS.map { stringResource(R.string.axis_percent, it) },
            timeLabels = listOf(stringResource(R.string.chart_start), stringResource(R.string.chart_now)),
        )
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LegendChip(stringResource(R.string.cpu_user), formats.formatPercent(user.toDouble()), colors.primary)
            LegendChip(stringResource(R.string.cpu_system), formats.formatPercent(system.toDouble()), colors.tertiary)
        }
    }
}

@Composable
private fun MemoryCard(reading: Reading, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    ContentCard(modifier, title = stringResource(R.string.memory_title), icon = Icons.Outlined.Memory, accent = Accent.SECONDARY) {
        MemoryBreakdown(
            bar = reading.state.memory,
            labels = listOf(R.string.memory_used, R.string.memory_buffers, R.string.memory_cached, R.string.memory_free),
            colors = listOf(colors.primary, colors.secondary, colors.tertiary, colors.surfaceContainerHighest),
        )
        HorizontalDivider(Modifier.padding(vertical = 20.dp), color = colors.outlineVariant)
        Text(stringResource(R.string.swap_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        MemoryBreakdown(
            bar = reading.state.swap,
            labels = listOf(R.string.memory_used, R.string.memory_free),
            colors = listOf(colors.primary, colors.surfaceContainerHighest),
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/** The used amount of the total, a bar of the segments and a legend line per segment. The last one is the free part. */
@Composable
private fun MemoryBreakdown(bar: MemoryBar, labels: List<Int>, colors: List<Color>, modifier: Modifier = Modifier) {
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
