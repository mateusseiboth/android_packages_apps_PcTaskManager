package org.lineageos.pctaskmanager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.TaskManagerUi
import org.lineageos.pctaskmanager.TaskManagerViewModel
import org.lineageos.pctaskmanager.core.DetailField
import org.lineageos.pctaskmanager.core.DetailsOrder
import org.lineageos.pctaskmanager.core.SortDirection
import org.lineageos.pctaskmanager.core.UidNames

private val STATE_TEXTS = mapOf(
    'R' to R.string.state_running,
    'S' to R.string.state_sleeping,
    'D' to R.string.state_waiting,
    'I' to R.string.state_idle,
    'T' to R.string.state_stopped,
    't' to R.string.state_stopped,
    'Z' to R.string.state_zombie,
)

/** The raw process list: PID, name, user, state, CPU, memory and threads; every column sorts. */
@Composable
fun DetailsPage(ui: TaskManagerUi, viewModel: TaskManagerViewModel) {
    ui.reading ?: return LoadingState(stringResource(R.string.loading))
    val formats = rememberFormats()
    val order = ui.controls.detailsOrder
    val unknown = stringResource(R.string.state_unknown)
    val columns = listOf(
        detailColumn(order, viewModel, DetailField.NAME, R.string.column_name, null),
        detailColumn(order, viewModel, DetailField.PID, R.string.column_pid, 90.dp),
        detailColumn(order, viewModel, DetailField.STATE, R.string.column_status, 110.dp),
        detailColumn(order, viewModel, DetailField.USER, R.string.column_user, 110.dp),
        detailColumn(order, viewModel, DetailField.CPU, R.string.column_cpu, 100.dp),
        detailColumn(order, viewModel, DetailField.MEMORY, R.string.column_memory, 110.dp),
        detailColumn(order, viewModel, DetailField.THREADS, R.string.column_threads, 100.dp),
    )
    val processes = ui.sortedDetails
    val states = STATE_TEXTS.mapValues { stringResource(it.value) }
    val rows = processes.map { process ->
        DataRow(
            process.pid,
            listOf(
                Cell(process.name),
                Cell(process.pid.toString()),
                Cell(states[process.state] ?: unknown),
                Cell(UidNames.format(process.uid)),
                Cell(formats.formatPercent(process.cpuPercent)),
                Cell(formats.formatMemory(process.memoryKb)),
                Cell(process.threads.toString()),
            ),
        )
    }
    val title = stringResource(R.string.tab_details)
    val hint = stringResource(R.string.details_hint)
    val tableTitle = stringResource(R.string.processes_title)
    val empty = stringResource(R.string.details_empty)
    LazyPage {
        item { TabHeader(title, hint, Icons.Outlined.TableChart) }
        gap()
        dataTable("details", tableTitle, Icons.Outlined.TableChart, columns, rows, empty)
    }
}

@Composable
private fun detailColumn(order: DetailsOrder, viewModel: TaskManagerViewModel, field: DetailField, title: Int, width: Dp?): TableColumn {
    val direction = SortDirection.ASCENDING.takeIf { order.isAscending } ?: SortDirection.DESCENDING
    return TableColumn(stringResource(title), width, direction.takeIf { order.field == field }) { viewModel.onDetailsHeaderClick(field) }
}
