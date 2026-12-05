package org.lineageos.pctaskmanager.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.TaskManagerUi
import org.lineageos.pctaskmanager.TaskManagerViewModel
import org.lineageos.pctaskmanager.core.AppEntry

/** The list page, or one app's page over it; the switch between them fades. */
@Composable
fun ProcessesTab(ui: TaskManagerUi, viewModel: TaskManagerViewModel) {
    AnimatedContent(
        targetState = ui.controls.selectedKey,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 40 }) togetherWith fadeOut(tween(120)) },
        label = "page",
    ) { key ->
        key?.let { AppDetailPage(it, ui, viewModel) } ?: ProcessesPage(ui, viewModel)
    }
}

@Composable
private fun ProcessesPage(ui: TaskManagerUi, viewModel: TaskManagerViewModel) {
    val reading = ui.reading ?: return LoadingState(stringResource(R.string.loading))
    val (apps, background) = ui.sortedApps.partition { it.packageName != null }
    val nameLabel = stringResource(R.string.column_task)
    val title = stringResource(R.string.tab_processes)
    val subtitle = stringResource(R.string.cpu_model_threads, reading.cpuModel.name, reading.cpuModel.threads)
    val tableLabel = stringResource(R.string.processes_title)
    LazyPage {
        item {
            PageHeader(
                title = title,
                subtitle = subtitle,
                leading = { IconTile(Icons.Outlined.MonitorHeart, Accent.PRIMARY, size = 56.dp) },
            )
        }
        gap()
        item { SummaryStats(reading) }
        gap()
        tableTitle(tableLabel, Icons.Outlined.Apps, apps.size + background.size)
        tableHeader(nameLabel, ui.controls.sortOrder, viewModel::onHeaderClick)
        groupRows("apps", R.string.group_apps, apps, ui, viewModel, isLastGroup = background.isEmpty())
        groupRows("background", R.string.group_background, background, ui, viewModel, isLastGroup = true)
        if (apps.isEmpty() && background.isEmpty()) item { CardSegment(isFirst = false, isLast = true) { Spacer(Modifier.height(4.dp)) } }
    }
}

private fun LazyListScope.groupRows(id: String, title: Int, rows: List<AppEntry>, ui: TaskManagerUi, viewModel: TaskManagerViewModel, isLastGroup: Boolean) {
    if (rows.isEmpty()) return
    item(key = "$id-label", contentType = "group-label") { GroupLabel(stringResource(title), rows.size) }
    itemsIndexed(rows, key = { _, app -> "$id:${app.key}" }) { index, app ->
        CardSegment(isFirst = false, isLast = isLastGroup && index == rows.lastIndex) {
            TableRowContent(app.label, app.packageName, app, viewModel.ticksPerSecond, app.packageName?.let(viewModel::findIcon)) {
                viewModel.onAppClick(app)
            }
        }
    }
}
