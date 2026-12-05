package org.lineageos.pctaskmanager.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.TaskManagerUi
import org.lineageos.pctaskmanager.TaskManagerViewModel

/** The list page, or one app's page over it; the switch between them fades. */
@Composable
fun TaskManagerApp(viewModel: TaskManagerViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    BackHandler(enabled = ui.controls.selectedKey != null, onBack = viewModel::onBack)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
        AnimatedContent(
            targetState = ui.controls.selectedKey,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 40 }) togetherWith fadeOut(tween(120)) },
            label = "page",
        ) { key ->
            key?.let { AppDetailPage(it, ui, viewModel) } ?: ListPage(ui, viewModel)
        }
    }
}

@Composable
private fun ListPage(ui: TaskManagerUi, viewModel: TaskManagerViewModel) {
    val reading = ui.reading ?: return LoadingState(stringResource(R.string.loading))
    val apps = ui.sortedApps
    val wakelocks by viewModel.wakelocks.collectAsStateWithLifecycle()
    val tableLabel = stringResource(R.string.processes_title)
    val nameLabel = stringResource(R.string.column_task)
    LazyPage {
        item {
            PageHeader(
                title = stringResource(R.string.app_name),
                subtitle = stringResource(R.string.cpu_model_threads, reading.cpuModel.name, reading.cpuModel.threads),
                leading = { IconTile(Icons.Outlined.MonitorHeart, Accent.PRIMARY, size = 56.dp) },
            )
        }
        gap()
        item { SummaryStats(reading) }
        gap()
        item { ResourcePanel(reading) }
        gap()
        wakelockSection(wakelocks)
        gap()
        tableTitle(tableLabel, Icons.Outlined.Apps, apps.size)
        tableHeader(nameLabel, ui.controls.sortOrder, viewModel::onHeaderClick)
        itemsIndexed(apps, key = { _, app -> app.key }) { index, app ->
            CardSegment(isFirst = false, isLast = index == apps.lastIndex) {
                TableRowContent(app.label, app.packageName, app, viewModel.ticksPerSecond, app.packageName?.let(viewModel::findIcon)) {
                    viewModel.onAppClick(app)
                }
            }
        }
        if (apps.isEmpty()) item { CardSegment(isFirst = false, isLast = true) { Spacer(Modifier.height(4.dp)) } }
    }
}
