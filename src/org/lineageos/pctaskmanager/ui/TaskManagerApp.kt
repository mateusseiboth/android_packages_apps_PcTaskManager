package org.lineageos.pctaskmanager.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MiscellaneousServices
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MiscellaneousServices
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.lineageos.pctaskmanager.R
import org.lineageos.pctaskmanager.TaskManagerUi
import org.lineageos.pctaskmanager.TaskManagerViewModel

/** The pages of the sidebar, in the order of Ctrl+1 to Ctrl+7. */
enum class TaskTab(val title: Int, val icon: ImageVector, val selectedIcon: ImageVector, val page: @Composable (TaskManagerUi, TaskManagerViewModel) -> Unit) {
    PROCESSES(R.string.tab_processes, Icons.Outlined.Apps, Icons.Filled.Apps, { ui, viewModel -> ProcessesTab(ui, viewModel) }),
    PERFORMANCE(R.string.tab_performance, Icons.Outlined.Speed, Icons.Filled.Speed, { ui, _ -> PerformancePage(ui) }),
    APP_HISTORY(R.string.tab_app_history, Icons.Outlined.History, Icons.Filled.History, { ui, viewModel -> AppHistoryPage(ui, viewModel) }),
    STARTUP(R.string.tab_startup, Icons.Outlined.RocketLaunch, Icons.Filled.RocketLaunch, { _, viewModel -> StartupPage(viewModel) }),
    USERS(R.string.tab_users, Icons.Outlined.Group, Icons.Filled.Group, { ui, viewModel -> UsersPage(ui, viewModel) }),
    DETAILS(R.string.tab_details, Icons.Outlined.TableChart, Icons.Filled.TableChart, { ui, viewModel -> DetailsPage(ui, viewModel) }),
    SERVICES(R.string.tab_services, Icons.Outlined.MiscellaneousServices, Icons.Filled.MiscellaneousServices, { _, viewModel -> ServicesPage(viewModel) }),
}

private val NUMBER_KEYS = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven)

/** The page a key press asks for (Ctrl+1 to 7, Ctrl+Tab, Ctrl+Shift+Tab), or null when it asks for none. */
private fun findShortcutTarget(event: KeyEvent, current: Int): Int? {
    if (event.type != KeyEventType.KeyDown || !event.isCtrlPressed) return null
    val count = TaskTab.entries.size
    NUMBER_KEYS.indexOf(event.key).takeIf { it in 0 until count }?.let { return it }
    if (event.key != Key.Tab) return null
    val step = (-1).takeIf { event.isShiftPressed } ?: 1
    return (current + step + count) % count
}

/** The sidebar of pages and the page beside it; an app's page opens over Processes. */
@Composable
fun TaskManagerApp(viewModel: TaskManagerViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val isAppOpen = tabIndex == TaskTab.PROCESSES.ordinal && ui.controls.selectedKey != null
    BackHandler(enabled = isAppOpen, onBack = viewModel::onBack)
    Box(
        Modifier.fillMaxSize().focusRequester(focus).focusable().onPreviewKeyEvent { event ->
            findShortcutTarget(event, tabIndex)?.also { tabIndex = it } != null
        },
    ) {
        AppWindow(
            sidebar = { isCompact ->
                Sidebar(stringResource(R.string.app_name), Icons.Outlined.MonitorHeart, isCompact) {
                    TaskTab.entries.forEach { tab ->
                        NavItem(stringResource(tab.title), tab.icon, tab.selectedIcon, tab.ordinal == tabIndex, isCompact) { tabIndex = tab.ordinal }
                    }
                    if (!isCompact) {
                        Text(
                            stringResource(R.string.shortcut_hint),
                            Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
        ) {
            AnimatedContent(
                targetState = tabIndex,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) },
                label = "tab",
            ) { index -> TaskTab.entries[index].page(ui, viewModel) }
        }
    }
}
