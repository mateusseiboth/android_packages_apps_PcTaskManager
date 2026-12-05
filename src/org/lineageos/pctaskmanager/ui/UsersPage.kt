package org.lineageos.pctaskmanager.ui

import android.os.UserHandle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.TaskManagerUi
import org.lineageos.pctaskmanager.TaskManagerViewModel
import org.lineageos.pctaskmanager.core.Formats
import org.lineageos.pctaskmanager.core.UserEntry

private const val SYSTEM_USER = 0

/** One card per user of the device: the headless system user and the person's own, each with its apps and totals. */
@Composable
fun UsersPage(ui: TaskManagerUi, viewModel: TaskManagerViewModel) {
    val reading = ui.reading ?: return LoadingState(stringResource(R.string.loading))
    val formats = rememberFormats()
    val currentUser = UserHandle.myUserId()
    val columns = listOf(
        TableColumn(stringResource(R.string.column_app)),
        TableColumn(stringResource(R.string.column_processes), 110.dp),
        TableColumn(stringResource(R.string.column_cpu), 110.dp),
        TableColumn(stringResource(R.string.column_memory), 120.dp),
    )
    val title = stringResource(R.string.tab_users)
    val hint = stringResource(R.string.users_hint)
    val empty = stringResource(R.string.users_empty)
    val blocks = reading.state.users.map { user ->
        val summary = stringResource(R.string.user_summary, user.processCount, formats.formatMemory(user.memoryKb), formats.formatPercent(user.cpuPercent))
        UserBlock(user, userTitle(user.userId, currentUser), summary, buildRows(user, formats, viewModel))
    }
    LazyPage {
        item { TabHeader(title, hint, Icons.Outlined.Group) }
        blocks.forEach { block ->
            gap()
            dataTable(
                id = "user-${block.user.userId}",
                title = block.title,
                icon = Icons.Outlined.Group,
                columns = columns,
                rows = block.rows,
                emptyText = empty,
                subtitle = block.summary,
                accent = Accent.PRIMARY.takeIf { block.user.userId == currentUser } ?: Accent.NEUTRAL,
            )
        }
    }
}

private class UserBlock(val user: UserEntry, val title: String, val summary: String, val rows: List<DataRow>)

@Composable
private fun userTitle(userId: Int, currentUser: Int): String {
    if (userId == SYSTEM_USER) return stringResource(R.string.user_system)
    if (userId == currentUser) return stringResource(R.string.user_current, userId)
    return stringResource(R.string.user_named, userId)
}

private fun buildRows(user: UserEntry, formats: Formats, viewModel: TaskManagerViewModel) = user.apps.map { app ->
    DataRow(
        app.key,
        listOf(
            Cell(app.label, app.packageName, leading = appLeading({ app.packageName?.let(viewModel::findIcon) }, app.label)),
            Cell(app.processes.size.toString()),
            Cell(formats.formatPercent(app.cpuPercent)),
            Cell(formats.formatMemory(app.memoryKb)),
        ),
    )
}
