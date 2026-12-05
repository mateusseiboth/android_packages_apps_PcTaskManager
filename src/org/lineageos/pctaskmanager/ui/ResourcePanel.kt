package org.lineageos.pctaskmanager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.Reading
import org.lineageos.pctaskmanager.core.MemoryBar

private const val HISTORY_CAPACITY = 60
private val WIDE_PANEL = 840.dp

/** "CPU & memory": the CPU chart, then the memory and swap bars side by side. */
@Composable
fun ResourcePanel(reading: Reading) {
    SubTitle(stringResource(R.string.cpu_memory_title))
    BoxWithConstraints {
        val cards = listOf<@Composable ColumnScope.() -> Unit>({ CpuCard(reading) }, { MemoryCard(reading) })
        // A wide window puts the CPU and the memory side by side; a narrow one stacks them.
        if (maxWidth < WIDE_PANEL) return@BoxWithConstraints SurfaceGroup(rows = cards)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            cards.forEach { card -> GroupRow(0, 1, Modifier.weight(1f).fillMaxHeight(), card) }
        }
    }
}

@Composable
private fun CpuCard(reading: Reading) {
    val colors = MaterialTheme.colorScheme
    val history = reading.state.cpuHistory
    val usage = reading.state.cpuUsage
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.cpu_model_threads, reading.cpuModel.name, reading.cpuModel.threads),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        LineChart(
            listOf(
                ChartSeries(history.map { it.userPercent }, colors.primary),
                ChartSeries(history.map { it.systemPercent }, colors.tertiary),
            ),
            capacity = HISTORY_CAPACITY,
            modifier = Modifier.padding(vertical = 15.dp),
        )
        Row(Modifier.fillMaxWidth()) {
            Legend(stringResource(R.string.cpu_user), "${usage.userPercent.roundToInt()}%", colors.primary, Modifier.weight(1f))
            Legend(stringResource(R.string.cpu_system), "${usage.systemPercent.roundToInt()}%", colors.tertiary, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MemoryCard(reading: Reading) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        MemoryChart(
            title = stringResource(R.string.memory_title),
            bar = reading.state.memory,
            labels = listOf(R.string.memory_used, R.string.memory_buffers, R.string.memory_cached, R.string.memory_free),
            colors = listOf(colors.primary, colors.secondary, colors.tertiary, colors.surfaceContainerHighest),
            modifier = Modifier.weight(1f),
        )
        MemoryChart(
            title = stringResource(R.string.swap_title),
            bar = reading.state.swap,
            labels = listOf(R.string.memory_used, R.string.memory_free),
            colors = listOf(colors.primary, colors.surfaceContainerHighest),
            modifier = Modifier.weight(1f),
        )
    }
}

/** A title, a bar with the used share and a legend line per segment. The last segment is the free part. */
@Composable
private fun MemoryChart(title: String, bar: MemoryBar, labels: List<Int>, colors: List<Color>, modifier: Modifier) {
    val formats = rememberFormats()
    Column(modifier.padding(bottom = 16.dp)) {
        Text(title, Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        StackedBar(
            fractions = bar.segmentsKb.dropLast(1).map { bar.fractionOf(it).toFloat() },
            colors = colors,
            modifier = Modifier.padding(16.dp),
        )
        labels.zip(bar.segmentsKb).zip(colors).forEach { (labelAndKb, color) ->
            Legend(
                stringResource(labelAndKb.first),
                formats.formatMemory(labelAndKb.second),
                color,
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}
