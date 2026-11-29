package org.lineageos.pctaskmanager

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.lineageos.pctaskmanager.core.AppEntry
import org.lineageos.pctaskmanager.core.CpuModel
import org.lineageos.pctaskmanager.core.EndTaskPolicy
import org.lineageos.pctaskmanager.core.ProcessReader
import org.lineageos.pctaskmanager.core.SortField
import org.lineageos.pctaskmanager.core.SortOrder
import org.lineageos.pctaskmanager.core.TaskManagerEngine
import org.lineageos.pctaskmanager.core.TaskManagerState
import org.lineageos.pctaskmanager.core.Wakelock

/** What the user picked: the table order, the open app and the app that could not be ended. */
data class Controls(
    val sortOrder: SortOrder = SortOrder.DEFAULT,
    val selectedKey: String? = null,
    val selectedLabel: String = "",
    val failedToEnd: String? = null,
)

data class Reading(val state: TaskManagerState, val cpuModel: CpuModel)

/** A wakelock with the owner's label, when it has one. */
data class WakelockRow(val wakelock: Wakelock, val owner: String?)

data class TaskManagerUi(val reading: Reading? = null, val controls: Controls = Controls()) {
    val sortedApps get() = reading?.state?.apps?.let(controls.sortOrder::sort).orEmpty()
    val selectedApp get() = controls.selectedKey?.let { reading?.state?.findApp(it) }
}

/** Samples /proc every two seconds while the screen is visible, and runs the user's actions. */
class TaskManagerViewModel(application: Application) : AndroidViewModel(application) {
    private val catalog = PackageAppCatalog(application.packageManager)
    private val reader = ProcessReader(ProcFileSource())
    private val engine = TaskManagerEngine(catalog)
    private val ender = AppEnder(application)
    private val controls = MutableStateFlow(Controls())

    val endTaskPolicy = EndTaskPolicy(setOf("android", "com.android.systemui", "com.android.phone", application.packageName))
    /** /proc counts CPU time in USER_HZ ticks, which Linux fixes at 100 per second. */
    val ticksPerSecond = 100L

    private val readings = flow<Reading?> {
        emit(null)
        val cpuModel = CpuModel.parse(ProcFileSource().read("/proc/cpuinfo").orEmpty())
        while (true) {
            emit(Reading(engine.onSample(reader.readSample(System.currentTimeMillis())), cpuModel))
            delay(REFRESH_MILLIS)
        }
    }.flowOn(Dispatchers.IO)

    val ui: StateFlow<TaskManagerUi> = combine(readings, controls, ::TaskManagerUi)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), TaskManagerUi())

    private val wakelockReader = WakelockReader(application)

    /** What keeps the system awake, read at the same pace as the processes. */
    val wakelocks: StateFlow<List<WakelockRow>> = flow {
        while (true) {
            emit(wakelockReader.readAll().map { WakelockRow(it, wakelockReader.findOwner(it.uid)) })
            delay(REFRESH_MILLIS)
        }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun findIcon(packageName: String): Bitmap? = catalog.findIcon(packageName)

    fun onHeaderClick(field: SortField) = controls.update { it.copy(sortOrder = it.sortOrder.onHeaderClick(field)) }

    fun onAppClick(app: AppEntry) = controls.update { it.copy(selectedKey = app.key, selectedLabel = app.label, failedToEnd = null) }

    fun onBack() = controls.update { it.copy(selectedKey = null, failedToEnd = null) }

    fun onEndTask(app: AppEntry) {
        val packageName = app.packageName ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { ender.forceStop(packageName) }
                .onSuccess { onBack() }
                .onFailure { controls.update { it.copy(failedToEnd = app.label) } }
        }
    }

    private companion object {
        const val REFRESH_MILLIS = 2_000L
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
