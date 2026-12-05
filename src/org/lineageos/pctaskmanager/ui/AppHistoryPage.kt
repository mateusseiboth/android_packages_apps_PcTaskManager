package org.lineageos.pctaskmanager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.TaskManagerUi
import org.lineageos.pctaskmanager.TaskManagerViewModel

/** What each app has used since the window opened: CPU time and network data, kept after the app closes. */
@Composable
fun AppHistoryPage(ui: TaskManagerUi, viewModel: TaskManagerViewModel) {
    val reading = ui.reading ?: return LoadingState(stringResource(R.string.loading))
    val formats = rememberFormats()
    val usage = reading.state.appHistory.sortedByDescending { it.cpuTicks }
    val running = stringResource(R.string.status_running)
    val closed = stringResource(R.string.status_closed)
    val columns = listOf(
        TableColumn(stringResource(R.string.column_app)),
        TableColumn(stringResource(R.string.column_cpu_time), 130.dp),
        TableColumn(stringResource(R.string.column_network_total), 140.dp),
        TableColumn(stringResource(R.string.column_status), 110.dp),
    )
    val rows = usage.map { app ->
        DataRow(
            app.key,
            listOf(
                Cell(app.label, app.packageName, leading = appLeading({ app.packageName?.let(viewModel::findIcon) }, app.label)),
                Cell(formats.formatCpuTime(app.cpuTicks, viewModel.ticksPerSecond)),
                Cell(formats.formatBytes(app.networkBytes)),
                Cell(if (app.isRunning) running else closed),
            ),
        )
    }
    val title = stringResource(R.string.tab_app_history)
    val hint = stringResource(R.string.app_history_hint)
    val empty = stringResource(R.string.app_history_empty)
    LazyPage {
        item { TabHeader(title, hint, Icons.Outlined.History) }
        gap()
        dataTable("history", title, Icons.Outlined.History, columns, rows, empty)
    }
}
