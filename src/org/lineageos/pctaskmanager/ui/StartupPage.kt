package org.lineageos.pctaskmanager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.TaskManagerViewModel
import org.lineageos.pctaskmanager.core.StartupApp

/** The apps that start with the PC, each with a switch to turn its start off or on. */
@Composable
fun StartupPage(viewModel: TaskManagerViewModel) {
    val startup by viewModel.startup.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadStartup() }
    val apps = startup.apps ?: return LoadingState(stringResource(R.string.loading))
    val columns = listOf(
        TableColumn(stringResource(R.string.column_app)),
        TableColumn(stringResource(R.string.column_status), 120.dp),
        TableColumn(stringResource(R.string.column_start_at_boot), 130.dp),
    )
    val rows = apps.sortedWith(compareByDescending<StartupApp> { it.isEnabled }.thenBy { it.label.lowercase() }).map { buildRow(it, viewModel) }
    val title = stringResource(R.string.tab_startup)
    val hint = stringResource(R.string.startup_hint)
    val empty = stringResource(R.string.startup_empty)
    val failure = startup.failedFor?.let { stringResource(R.string.startup_failed, it) }
    LazyPage {
        item { TabHeader(title, hint, Icons.Outlined.RocketLaunch) }
        failure?.let { message ->
            gap()
            item { Banner(Icons.Outlined.ErrorOutline, message) }
        }
        gap()
        dataTable("startup", title, Icons.Outlined.RocketLaunch, columns, rows, empty)
    }
}

@Composable
private fun buildRow(app: StartupApp, viewModel: TaskManagerViewModel): DataRow {
    val status = stringResource(R.string.status_enabled).takeIf { app.isEnabled } ?: stringResource(R.string.status_disabled)
    val accent = Accent.PRIMARY.takeIf { app.isEnabled } ?: Accent.NEUTRAL
    return DataRow(
        app.packageName,
        listOf(
            Cell(app.label, app.packageName, leading = appLeading({ viewModel.findIcon(app.packageName) }, app.label)),
            Cell(content = { TonalLabel(status, accent) }),
            Cell(
                content = {
                    Switch(
                        checked = app.isEnabled,
                        onCheckedChange = { viewModel.onStartupToggle(app, it) },
                        enabled = viewModel.isStartupChangeable(app),
                    )
                },
            ),
        ),
    )
}
