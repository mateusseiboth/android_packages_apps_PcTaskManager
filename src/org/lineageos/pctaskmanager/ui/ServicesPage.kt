package org.lineageos.pctaskmanager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MiscellaneousServices
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.TaskManagerViewModel

/** The services running now, then what keeps the PC awake. */
@Composable
fun ServicesPage(viewModel: TaskManagerViewModel) {
    val services by viewModel.services.collectAsStateWithLifecycle()
    val wakelocks by viewModel.wakelocks.collectAsStateWithLifecycle()
    val running = services ?: return LoadingState(stringResource(R.string.loading))
    val formats = rememberFormats()
    val foreground = stringResource(R.string.status_foreground)
    val background = stringResource(R.string.status_background)
    val columns = listOf(
        TableColumn(stringResource(R.string.column_service)),
        TableColumn(stringResource(R.string.column_pid), 90.dp),
        TableColumn(stringResource(R.string.column_status), 120.dp),
        TableColumn(stringResource(R.string.column_running_for), 120.dp),
    )
    val rows = running.sortedByDescending { it.service.runningMillis }.map { row ->
        val service = row.service
        DataRow(
            "${service.userId}:${service.component}:${service.pid}",
            listOf(
                Cell(
                    service.shortName,
                    listOfNotNull(row.label, service.processName).distinct().joinToString(", "),
                    leading = appLeading({ viewModel.findIcon(service.packageName) }, row.label ?: service.packageName),
                ),
                Cell(service.pid.toString()),
                Cell(foreground.takeIf { service.isForeground } ?: background),
                Cell(formats.formatActiveTime(service.runningMillis)),
            ),
        )
    }
    val title = stringResource(R.string.tab_services)
    val hint = stringResource(R.string.services_hint)
    val empty = stringResource(R.string.services_empty)
    LazyPage {
        item { TabHeader(title, hint, Icons.Outlined.MiscellaneousServices) }
        gap()
        dataTable("services", title, Icons.Outlined.MiscellaneousServices, columns, rows, empty)
        gap()
        wakelockSection(wakelocks)
    }
}
