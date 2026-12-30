package org.lineageos.pctaskmanager.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.Reading
import org.lineageos.pctaskmanager.TaskManagerUi
import org.lineageos.pctaskmanager.core.DiskState
import org.lineageos.pctaskmanager.core.Formats
import org.lineageos.pctaskmanager.core.GpuState
import org.lineageos.pctaskmanager.core.NetworkState
import org.lineageos.pctaskmanager.core.RateScale
import kotlin.math.roundToInt

private val WIDE_PERFORMANCE = 900.dp
private val LIST_WIDTH = 320.dp
private const val CPU_ID = "cpu"
private const val MEMORY_ID = "memory"
private const val OVERVIEW_ID = "overview"
private val OVERVIEW_CARD_WIDTH = 200.dp
private const val OVERVIEW_MIN_COLUMNS = 2
private const val OVERVIEW_MAX_COLUMNS = 4

/** One measured resource: its row in the list on the left and the detail card on the right. */
private class Resource(
    val id: String,
    val title: String,
    val subtitle: String,
    val value: String,
    val icon: ImageVector,
    val accent: Accent,
    val color: Color,
    val points: List<Offset>,
    val detail: @Composable (Modifier) -> Unit,
)

/** CPU, memory, each disk, each network and each GPU, with live graphs; pick one in the list to see its details. */
@Composable
fun PerformancePage(ui: TaskManagerUi) {
    val reading = ui.reading ?: return LoadingState(stringResource(R.string.loading))
    var selectedId by rememberSaveable { mutableStateOf(OVERVIEW_ID) }
    val measured = buildResources(reading)
    val resources = listOf(overviewResource(measured) { selectedId = it }) + measured
    val selected = resources.firstOrNull { it.id == selectedId } ?: resources.first()
    ScrollingPage {
        PageHeader(
            title = stringResource(R.string.tab_performance),
            subtitle = stringResource(R.string.cpu_model_threads, reading.cpuModel.name, reading.cpuModel.threads),
            leading = { IconTile(Icons.Outlined.Speed, Accent.PRIMARY, size = 56.dp) },
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < WIDE_PERFORMANCE) {
                return@BoxWithConstraints Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                    ResourceList(resources, selected.id, Modifier.fillMaxWidth()) { selectedId = it }
                    selected.detail(Modifier.fillMaxWidth())
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                ResourceList(resources, selected.id, Modifier.width(LIST_WIDTH)) { selectedId = it }
                selected.detail(Modifier.weight(1f))
            }
        }
    }
}

/** The first entry: every resource as a live card; a click opens that resource's detail. */
@Composable
private fun overviewResource(resources: List<Resource>, onSelect: (String) -> Unit) = Resource(
    OVERVIEW_ID,
    stringResource(R.string.perf_overview),
    stringResource(R.string.perf_overview_count, resources.size),
    "",
    Icons.Outlined.Dashboard,
    Accent.PRIMARY,
    MaterialTheme.colorScheme.primary,
    emptyList(),
) { modifier -> OverviewGrid(resources, modifier, onSelect) }

@Composable
private fun OverviewGrid(resources: List<Resource>, modifier: Modifier, onSelect: (String) -> Unit) {
    BoxWithConstraints(modifier) {
        val columns = (maxWidth / OVERVIEW_CARD_WIDTH).toInt().coerceIn(OVERVIEW_MIN_COLUMNS, OVERVIEW_MAX_COLUMNS)
        Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
            resources.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    row.forEach { OverviewCard(it, Modifier.weight(1f).fillMaxHeight()) { onSelect(it.id) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun OverviewCard(resource: Resource, modifier: Modifier, onClick: () -> Unit) {
    StatCard(
        label = resource.title,
        value = resource.value,
        icon = resource.icon,
        accent = resource.accent,
        modifier = modifier.clip(CARD_SHAPE).clickable(onClick = onClick),
        caption = resource.subtitle,
        footer = { Sparkline(resource.points, resource.color) },
    )
}

@Composable
private fun buildResources(reading: Reading): List<Resource> {
    val performance = reading.state.performance
    return listOf(cpuResource(reading), memoryResource(reading)) +
        performance.disks.map { diskResource(it) } +
        performance.networks.map { networkResource(it) } +
        performance.gpus.mapIndexed { index, gpu -> gpuResource(gpu, index) }
}

@Composable
private fun ResourceList(resources: List<Resource>, selectedId: String, modifier: Modifier, onSelect: (String) -> Unit) {
    Surface(modifier, shape = CARD_SHAPE, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            resources.forEach { resource -> ResourceTile(resource, resource.id == selectedId) { onSelect(resource.id) } }
        }
    }
}

@Composable
private fun ResourceTile(resource: Resource, isSelected: Boolean, onClick: () -> Unit) {
    HoverRow(onClick = onClick, isSelected = isSelected, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 12.dp)) {
        IconTile(resource.icon, resource.accent, size = 40.dp, shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
        Column(Modifier.weight(1f)) {
            Text(resource.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                resource.subtitle,
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Canvas(Modifier.width(64.dp).height(32.dp)) { drawSmoothSeries(resource.points, resource.color, 1.5.dp.toPx(), fillAlpha = 0.2f) }
    }
}

@Composable
private fun cpuResource(reading: Reading): Resource {
    val colors = MaterialTheme.colorScheme
    val formats = rememberFormats()
    val state = reading.state
    val totals = state.cpuHistory.map { it.userPercent + it.systemPercent }
    return Resource(
        CPU_ID,
        stringResource(R.string.column_cpu_short),
        listOf(formats.formatPercent(state.cpuUsage.totalPercent), formats.formatSpeed(state.performance.speedMhz)).joinToString(SEPARATOR),
        formats.formatPercent(state.cpuUsage.totalPercent),
        Icons.Outlined.DeveloperBoard,
        Accent.PRIMARY,
        colors.primary,
        buildUnitPoints(totals),
    ) { modifier -> CpuDetail(reading, modifier) }
}

@Composable
private fun CpuDetail(reading: Reading, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val formats = rememberFormats()
    val state = reading.state
    val performance = state.performance
    ContentCard(modifier, title = stringResource(R.string.column_cpu_short), subtitle = reading.cpuModel.name, icon = Icons.Outlined.DeveloperBoard) {
        AreaChart(
            listOf(
                UnitSeries(buildUnitPoints(state.cpuHistory.map { it.userPercent }), colors.primary),
                UnitSeries(buildUnitPoints(state.cpuHistory.map { it.systemPercent }), colors.tertiary),
            ),
            axisLabels = percentAxis(),
            timeLabels = timeAxis(),
        )
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LegendChip(stringResource(R.string.cpu_user), formats.formatPercent(state.cpuUsage.userPercent), colors.primary)
            LegendChip(stringResource(R.string.cpu_system), formats.formatPercent(state.cpuUsage.systemPercent), colors.tertiary)
        }
        DetailDivider()
        FactGrid(
            listOf(
                stringResource(R.string.fact_utilization) to formats.formatPercent(state.cpuUsage.totalPercent),
                stringResource(R.string.fact_speed) to formats.formatSpeed(performance.speedMhz),
                stringResource(R.string.fact_max_speed) to formats.formatSpeed(performance.maxSpeedMhz),
                stringResource(R.string.fact_cores) to reading.cpuModel.cores.toString(),
                stringResource(R.string.fact_logical) to reading.cpuModel.threads.toString(),
                stringResource(R.string.fact_processes) to performance.processCount.toString(),
                stringResource(R.string.fact_threads) to performance.threadCount.toString(),
                stringResource(R.string.fact_uptime) to formats.formatUptime(performance.uptimeSeconds),
            ),
        )
    }
}

@Composable
private fun memoryResource(reading: Reading): Resource {
    val formats = rememberFormats()
    val bar = reading.state.memory
    return Resource(
        MEMORY_ID,
        stringResource(R.string.tab_memory),
        formats.formatMemory(bar.usedKb) + " " + stringResource(R.string.of_total, formats.formatMemory(bar.totalKb)),
        formats.formatMemory(bar.usedKb),
        Icons.Outlined.Memory,
        Accent.SECONDARY,
        MaterialTheme.colorScheme.secondary,
        buildUnitPoints(reading.state.performance.memoryHistory),
    ) { modifier -> MemoryDetail(reading, modifier) }
}

@Composable
private fun MemoryDetail(reading: Reading, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val formats = rememberFormats()
    val state = reading.state
    val memory = state.memory
    ContentCard(modifier, title = stringResource(R.string.tab_memory), subtitle = formats.formatMemory(memory.totalKb), icon = Icons.Outlined.Memory, accent = Accent.SECONDARY) {
        AreaChart(
            listOf(UnitSeries(buildUnitPoints(state.performance.memoryHistory), colors.secondary)),
            axisLabels = percentAxis(),
            timeLabels = timeAxis(),
        )
        DetailDivider()
        MemoryBreakdown(
            bar = memory,
            labels = listOf(R.string.memory_used, R.string.memory_buffers, R.string.memory_cached, R.string.memory_free),
            colors = listOf(colors.primary, colors.secondary, colors.tertiary, colors.surfaceContainerHighest),
        )
        DetailDivider()
        Text(stringResource(R.string.swap_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        MemoryBreakdown(
            bar = state.swap,
            labels = listOf(R.string.memory_used, R.string.memory_free),
            colors = listOf(colors.primary, colors.surfaceContainerHighest),
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun diskResource(disk: DiskState): Resource {
    val formats = rememberFormats()
    return Resource(
        "disk:${disk.name}",
        stringResource(R.string.perf_disk, disk.name),
        listOf(formats.formatPercent(disk.activePercent), formats.formatRate(disk.readBytesPerSecond + disk.writeBytesPerSecond)).joinToString(SEPARATOR),
        formats.formatPercent(disk.activePercent),
        Icons.Outlined.Storage,
        Accent.TERTIARY,
        MaterialTheme.colorScheme.tertiary,
        buildUnitPoints(disk.activeHistory),
    ) { modifier -> DiskDetail(disk, modifier) }
}

@Composable
private fun DiskDetail(disk: DiskState, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val formats = rememberFormats()
    val ceiling = RateScale.ceiling((disk.readHistory + disk.writeHistory).maxOrNull() ?: 0.0)
    ContentCard(modifier, title = stringResource(R.string.perf_disk, disk.name), icon = Icons.Outlined.Storage, accent = Accent.TERTIARY) {
        Text(stringResource(R.string.fact_active_time), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        AreaChart(
            listOf(UnitSeries(buildUnitPoints(disk.activeHistory), colors.tertiary)),
            axisLabels = percentAxis(),
            timeLabels = timeAxis(),
            modifier = Modifier.padding(top = 12.dp),
            height = 140.dp,
        )
        DetailDivider()
        Text(stringResource(R.string.fact_transfer_rate), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        AreaChart(
            listOf(
                UnitSeries(buildRatePoints(disk.readHistory, ceiling), colors.primary),
                UnitSeries(buildRatePoints(disk.writeHistory, ceiling), colors.secondary),
            ),
            axisLabels = rateAxis(formats, ceiling),
            timeLabels = timeAxis(),
            modifier = Modifier.padding(top = 12.dp),
            height = 140.dp,
        )
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LegendChip(stringResource(R.string.fact_read), formats.formatRate(disk.readBytesPerSecond), colors.primary)
            LegendChip(stringResource(R.string.fact_write), formats.formatRate(disk.writeBytesPerSecond), colors.secondary)
        }
        DetailDivider()
        FactGrid(
            listOf(
                stringResource(R.string.fact_active_time) to formats.formatPercent(disk.activePercent),
                stringResource(R.string.fact_read_speed) to formats.formatRate(disk.readBytesPerSecond),
                stringResource(R.string.fact_write_speed) to formats.formatRate(disk.writeBytesPerSecond),
            ),
        )
    }
}

@Composable
private fun networkResource(network: NetworkState): Resource {
    val formats = rememberFormats()
    val combined = network.receiveHistory.zip(network.sendHistory) { received, sent -> received + sent }
    val ceiling = RateScale.ceiling(combined.maxOrNull() ?: 0.0)
    return Resource(
        "net:${network.name}",
        stringResource(R.string.perf_network, network.name),
        stringResource(R.string.perf_receive_send, formats.formatRate(network.receiveBytesPerSecond), formats.formatRate(network.sendBytesPerSecond)),
        formats.formatRate(network.receiveBytesPerSecond + network.sendBytesPerSecond),
        Icons.Outlined.Lan,
        Accent.PRIMARY,
        MaterialTheme.colorScheme.primary,
        buildRatePoints(combined, ceiling),
    ) { modifier -> NetworkDetail(network, modifier) }
}

@Composable
private fun NetworkDetail(network: NetworkState, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val formats = rememberFormats()
    val ceiling = RateScale.ceiling((network.receiveHistory + network.sendHistory).maxOrNull() ?: 0.0)
    ContentCard(modifier, title = stringResource(R.string.perf_network, network.name), icon = Icons.Outlined.Lan) {
        AreaChart(
            listOf(
                UnitSeries(buildRatePoints(network.receiveHistory, ceiling), colors.primary),
                UnitSeries(buildRatePoints(network.sendHistory, ceiling), colors.tertiary),
            ),
            axisLabels = rateAxis(formats, ceiling),
            timeLabels = timeAxis(),
        )
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LegendChip(stringResource(R.string.fact_receive), formats.formatRate(network.receiveBytesPerSecond), colors.primary)
            LegendChip(stringResource(R.string.fact_send), formats.formatRate(network.sendBytesPerSecond), colors.tertiary)
        }
        DetailDivider()
        FactGrid(
            listOf(
                stringResource(R.string.fact_receive) to formats.formatRate(network.receiveBytesPerSecond),
                stringResource(R.string.fact_send) to formats.formatRate(network.sendBytesPerSecond),
                stringResource(R.string.fact_interface) to network.name,
            ),
        )
    }
}

@Composable
private fun gpuResource(gpu: GpuState, index: Int): Resource {
    val formats = rememberFormats()
    val value = gpu.busyPercent?.let { formats.formatPercent(it) } ?: gpu.temperatureCelsius?.let { formatCelsius(it) } ?: gpu.name
    // Numbered like a PC task manager (GPU 0, GPU 1), with the name under it: two cards can share a name.
    val title = stringResource(R.string.perf_gpu_numbered, index)
    return Resource(
        "gpu:${gpu.card}",
        title,
        listOf(gpu.name, value).distinct().joinToString(SEPARATOR),
        value,
        Icons.Outlined.Tv,
        Accent.SECONDARY,
        MaterialTheme.colorScheme.secondary,
        buildUnitPoints(gpu.busyHistory),
    ) { modifier -> GpuDetail(gpu, title, modifier) }
}

@Composable
private fun formatCelsius(celsius: Double) = stringResource(R.string.value_celsius, celsius.roundToInt())

/** nouveau and i915 report no load: their GPU shows without a chart, with what the driver does report. */
@Composable
private fun GpuDetail(gpu: GpuState, title: String, modifier: Modifier) {
    val formats = rememberFormats()
    val dedicated = formatUsedOfTotal(formats, gpu.vramUsedKb, gpu.vramTotalKb)
    val shared = formatUsedOfTotal(formats, gpu.gttUsedKb, gpu.gttTotalKb)
    val utilization = gpu.busyPercent?.let { formats.formatPercent(it) } ?: stringResource(R.string.gpu_load_not_reported)
    ContentCard(modifier, title = title, subtitle = gpu.name, icon = Icons.Outlined.Tv, accent = Accent.SECONDARY) {
        gpu.busyPercent?.let {
            AreaChart(
                listOf(UnitSeries(buildUnitPoints(gpu.busyHistory), MaterialTheme.colorScheme.secondary)),
                axisLabels = percentAxis(),
                timeLabels = timeAxis(),
            )
            DetailDivider()
        }
        FactGrid(
            listOfNotNull(
                stringResource(R.string.fact_utilization) to utilization,
                gpu.temperatureCelsius?.let { stringResource(R.string.fact_temperature) to formatCelsius(it) },
                dedicated?.let { stringResource(R.string.fact_dedicated_memory) to it },
                shared?.let { stringResource(R.string.fact_shared_memory) to it },
                gpu.driver.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.fact_driver) to it },
            ),
        )
    }
}

/** "1.2 GB of 4 GB", or null when the driver reports no such memory. */
@Composable
private fun formatUsedOfTotal(formats: Formats, usedKb: Long, totalKb: Long): String? =
    totalKb.takeIf { it > 0 }?.let { formats.formatMemory(usedKb) + " " + stringResource(R.string.of_total, formats.formatMemory(it)) }

@Composable
private fun DetailDivider() = HorizontalDivider(Modifier.padding(vertical = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun percentAxis() = AXIS_STEPS.map { stringResource(R.string.axis_percent, it) }

@Composable
private fun timeAxis() = listOf(stringResource(R.string.chart_start), stringResource(R.string.chart_now))

@Composable
private fun rateAxis(formats: Formats, ceiling: Double) = listOf(formats.formatRate(ceiling), formats.formatRate(ceiling / 2), formats.formatRate(0.0))

private const val SEPARATOR = "  "
