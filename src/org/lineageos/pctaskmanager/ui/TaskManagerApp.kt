package org.lineageos.pctaskmanager.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.TaskManagerUi
import org.lineageos.pctaskmanager.TaskManagerViewModel

private val PAGE_MAX_WIDTH = 1280.dp
val PAGE_PADDING = PaddingValues(horizontal = 32.dp, vertical = 16.dp)

@Composable
fun TaskManagerApp(viewModel: TaskManagerViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    BackHandler(enabled = ui.controls.selectedKey != null, onBack = viewModel::onBack)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            ui.controls.selectedKey?.let { AppDetailPage(ui, viewModel) } ?: ListPage(ui, viewModel)
        }
    }
}

/** A centered column, as wide as the window up to [PAGE_MAX_WIDTH]. */
@Composable
fun Page(content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.widthIn(max = PAGE_MAX_WIDTH).fillMaxHeight(),
        contentPadding = PAGE_PADDING,
        verticalArrangement = Arrangement.spacedBy(GROUP_SPACING),
        content = content,
    )
}

/** Shown until the first reading arrives. */
@Composable
private fun LoadingPage() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun ListPage(ui: TaskManagerUi, viewModel: TaskManagerViewModel) {
    val reading = ui.reading ?: return LoadingPage()
    val apps = ui.sortedApps
    val taskLabel = stringResource(R.string.column_task)
    val wakelocks by viewModel.wakelocks.collectAsStateWithLifecycle()
    Page {
        item {
            Text(
                stringResource(R.string.app_name),
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        item { ResourcePanel(reading) }
        wakelockSection(wakelocks)
        item { SubTitle(stringResource(R.string.processes_title)) }
        item {
            GroupRow(0, apps.size + 1) { TableHeaderRow(taskLabel, ui.controls.sortOrder, viewModel::onHeaderClick) }
        }
        itemsIndexed(apps, key = { _, app -> app.key }) { index, app ->
            GroupRow(index + 1, apps.size + 1) {
                TableRowContent(app.label, app, viewModel.ticksPerSecond, app.packageName?.let(viewModel::findIcon)) {
                    viewModel.onAppClick(app)
                }
            }
        }
    }
}
