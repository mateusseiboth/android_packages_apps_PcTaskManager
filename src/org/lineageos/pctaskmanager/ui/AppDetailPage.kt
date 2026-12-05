package org.lineageos.pctaskmanager.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.TaskManagerUi
import org.lineageos.pctaskmanager.TaskManagerViewModel
import org.lineageos.pctaskmanager.core.AppEntry

/** One app ([key]): its totals, its processes and the "End task" button. */
@Composable
fun AppDetailPage(key: String, ui: TaskManagerUi, viewModel: TaskManagerViewModel) {
    val app = ui.reading?.state?.findApp(key) ?: return AppGonePage(ui.controls.selectedLabel, viewModel::onBack)
    val order = ui.controls.sortOrder
    val processes = order.sort(app.processes)
    val tableLabel = stringResource(R.string.processes_title)
    val nameLabel = stringResource(R.string.column_process)
    LazyPage {
        item { DetailHeader(app, viewModel) }
        ui.controls.failedToEnd?.let { label ->
            gap()
            item { Banner(Icons.Outlined.ErrorOutline, stringResource(R.string.end_task_failed, label)) }
        }
        gap()
        item { AppStats(app, viewModel.ticksPerSecond) }
        gap()
        tableTitle(tableLabel, Icons.Outlined.Memory, processes.size)
        tableHeader(nameLabel, order, viewModel::onHeaderClick)
        itemsIndexed(processes, key = { _, process -> process.pid }) { index, process ->
            CardSegment(isFirst = false, isLast = index == processes.lastIndex) {
                TableRowContent(stringResource(R.string.process_name_pid, process.name, process.pid), null, process, viewModel.ticksPerSecond, icon = null)
            }
        }
        if (processes.isEmpty()) item { CardSegment(isFirst = false, isLast = true) { Spacer(Modifier.height(4.dp)) } }
    }
}

@Composable
private fun DetailHeader(app: AppEntry, viewModel: TaskManagerViewModel) {
    val icon = remember(app.packageName) { app.packageName?.let(viewModel::findIcon)?.asImageBitmap() }
    PageHeader(
        title = app.label,
        subtitle = app.packageName,
        leading = {
            FilledTonalIconButton(onClick = viewModel::onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            AppAvatar(icon, app.label, 56.dp)
        },
        actions = {
            Button(
                onClick = { viewModel.onEndTask(app) },
                enabled = viewModel.endTaskPolicy.isEndable(app),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(Icons.Outlined.StopCircle, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Text(stringResource(R.string.end_task), Modifier.padding(start = ButtonDefaults.IconSpacing))
            }
        },
    )
}

/** The app's totals: CPU usage, memory, CPU time and how many processes it runs. */
@Composable
private fun AppStats(app: AppEntry, ticksPerSecond: Long) {
    val formats = rememberFormats()
    val cpu = animateNumber(app.cpuPercent.toFloat())
    StatGrid(
        listOf<@Composable (Modifier) -> Unit>(
            { modifier ->
                StatCard(stringResource(R.string.column_cpu), formats.formatPercent(cpu.toDouble()), Icons.Outlined.DeveloperBoard, Accent.PRIMARY, modifier) {
                    UsagePill(cpu / 100f, height = 8.dp)
                }
            },
            { modifier -> StatCard(stringResource(R.string.column_memory), formats.formatMemory(app.memoryKb), Icons.Outlined.Memory, Accent.SECONDARY, modifier) },
            { modifier ->
                StatCard(stringResource(R.string.column_cpu_time), formats.formatCpuTime(app.cpuTicks, ticksPerSecond), Icons.Outlined.Schedule, Accent.TERTIARY, modifier)
            },
            { modifier -> StatCard(stringResource(R.string.processes_title), app.processes.size.toString(), Icons.Outlined.Apps, Accent.NEUTRAL, modifier) },
        ),
    )
}

/** The app stopped while its page was open: say so and offer the way back. */
@Composable
private fun AppGonePage(label: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(Icons.Outlined.SearchOff, stringResource(R.string.app_not_running, label)) {
            FilledTonalButton(onClick = onBack, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Text(stringResource(R.string.back), Modifier.padding(start = ButtonDefaults.IconSpacing))
            }
        }
    }
}
