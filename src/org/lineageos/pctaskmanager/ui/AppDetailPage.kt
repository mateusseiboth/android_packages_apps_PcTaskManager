package org.lineageos.pctaskmanager.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.TaskManagerUi
import org.lineageos.pctaskmanager.TaskManagerViewModel
import org.lineageos.pctaskmanager.core.AppEntry

/** One app: its totals, its processes and the "End task" button. */
@Composable
fun AppDetailPage(ui: TaskManagerUi, viewModel: TaskManagerViewModel) {
    val app = ui.selectedApp ?: return AppGonePage(ui.controls.selectedLabel, viewModel::onBack)
    val order = ui.controls.sortOrder
    val processes = order.sort(app.processes)
    val appLabel = stringResource(R.string.column_app)
    val processLabel = stringResource(R.string.column_process)
    Page {
        item { DetailHeader(app, viewModel) }
        ui.controls.failedToEnd?.let { label -> item { ErrorLine(stringResource(R.string.end_task_failed, label)) } }
        item { Spacer(Modifier.height(16.dp)) }
        item { GroupRow(0, 2) { TableHeaderRow(appLabel, order, viewModel::onHeaderClick) } }
        item {
            GroupRow(1, 2) {
                TableRowContent(app.label, app, viewModel.ticksPerSecond, app.packageName?.let(viewModel::findIcon))
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
        item { GroupRow(0, processes.size + 1) { TableHeaderRow(processLabel, order, viewModel::onHeaderClick) } }
        itemsIndexed(processes, key = { _, process -> process.pid }) { index, process ->
            GroupRow(index + 1, processes.size + 1) {
                TableRowContent(stringResource(R.string.process_name_pid, process.name, process.pid), process, viewModel.ticksPerSecond, icon = null)
            }
        }
    }
}

@Composable
private fun DetailHeader(app: AppEntry, viewModel: TaskManagerViewModel) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BackButton(viewModel::onBack)
        Spacer(Modifier.width(10.dp))
        RowIcon(app.packageName?.let(viewModel::findIcon))
        Row(Modifier.weight(1f)) { SubTitle(app.label) }
        Button(
            onClick = { viewModel.onEndTask(app) },
            enabled = viewModel.endTaskPolicy.isEndable(app),
            shape = RoundedCornerShape(30.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
        ) { Text(stringResource(R.string.end_task)) }
    }
}

@Composable
private fun AppGonePage(label: String, onBack: () -> Unit) {
    Page {
        item { BackButton(onBack) }
        item { SubTitle(stringResource(R.string.app_not_running, label)) }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    TextButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.back))
    }
}

@Composable
private fun ErrorLine(text: String) {
    Text(text, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}
