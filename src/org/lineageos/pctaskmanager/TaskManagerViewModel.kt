package org.lineageos.pctaskmanager

import android.app.Application
import android.graphics.Bitmap
import android.net.TrafficStats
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
import org.lineageos.pctaskmanager.core.DetailField
import org.lineageos.pctaskmanager.core.DetailsOrder
import org.lineageos.pctaskmanager.core.EndTaskPolicy
import org.lineageos.pctaskmanager.core.ProcessReader
import org.lineageos.pctaskmanager.core.ServiceEntry
import org.lineageos.pctaskmanager.core.SnapshotProcSource
import org.lineageos.pctaskmanager.core.SortField
import org.lineageos.pctaskmanager.core.SortOrder
import org.lineageos.pctaskmanager.core.TaskManagerEngine
import org.lineageos.pctaskmanager.core.StartupApp
import org.lineageos.pctaskmanager.core.TaskManagerState
import org.lineageos.pctaskmanager.core.Wakelock

/** What the user picked: the table order, the open app and the app that could not be ended. */
data class Controls(
    val sortOrder: SortOrder = SortOrder.DEFAULT,
    val selectedKey: String? = null,
    val selectedLabel: String = "",
    val failedToEnd: String? = null,
    val detailsOrder: DetailsOrder = DetailsOrder(),
)

data class Reading(val state: TaskManagerState, val cpuModel: CpuModel)

/** A wakelock with the owner's label, when it has one. */
data class WakelockRow(val wakelock: Wakelock, val owner: String?)

/** A running service with its app's label, when it has one. */
data class ServiceRow(val service: ServiceEntry, val label: String?)

/** The startup apps (null while they are being read) and the app that could not be changed. */
data class StartupUi(val apps: List<StartupApp>? = null, val failedFor: String? = null)

data class TaskManagerUi(val reading: Reading? = null, val controls: Controls = Controls()) {
    val sortedApps get() = reading?.state?.apps?.let(controls.sortOrder::sort).orEmpty()
    val sortedDetails get() = reading?.state?.apps?.flatMap { it.processes }?.let(controls.detailsOrder::sort).orEmpty()
    val selectedApp get() = controls.selectedKey?.let { reading?.state?.findApp(it) }
}

/** Samples the processes (pc-procd) and /proc every two seconds while the screen is visible, and runs the user's actions. */
class TaskManagerViewModel(application: Application) : AndroidViewModel(application) {
    private val catalog = PackageAppCatalog(application.packageManager)
    private val reader = ProcessReader(
        SnapshotProcSource(ProcDaemon::fetch, ProcFileSource()),
        uidBytes = this::readUidBytes,
    )
    private val engine = TaskManagerEngine(catalog)
    private val ender = AppEnder(application)
    private val controls = MutableStateFlow(Controls())

    private val protectedPackages = setOf("android", "com.android.systemui", "com.android.phone", application.packageName)
    val endTaskPolicy = EndTaskPolicy(protectedPackages)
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

    private val serviceReader = ServiceReader()

    /** The running services, read while the Services page is open. */
    val services: StateFlow<List<ServiceRow>?> = flow<List<ServiceRow>?> {
        emit(null)
        while (true) {
            emit(serviceReader.readAll().map { ServiceRow(it, catalog.findLabel(it.packageName)) })
            delay(REFRESH_MILLIS)
        }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val startupController = StartupController(application)
    private val startupState = MutableStateFlow(StartupUi())
    val startup: StateFlow<StartupUi> = startupState

    /** Reads the apps that start with the PC; called when the Startup page opens. */
    fun loadStartup() {
        viewModelScope.launch(Dispatchers.IO) {
            val apps = runCatching { startupController.readAll() }.getOrDefault(emptyList())
            startupState.update { it.copy(apps = apps) }
        }
    }

    fun isStartupChangeable(app: StartupApp) = app.packageName !in protectedPackages

    fun onStartupToggle(app: StartupApp, isEnabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { startupController.setEnabled(app, isEnabled) }
                .onSuccess { startupState.update { it.copy(failedFor = null) } }
                .onFailure { startupState.update { state -> state.copy(failedFor = app.label) } }
            loadStartup()
        }
    }

    fun onDetailsHeaderClick(field: DetailField) = controls.update { it.copy(detailsOrder = it.detailsOrder.onHeaderClick(field)) }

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

    /** Bytes the uid sent and received since boot; null where the system does not count them for this app. */
    private fun readUidBytes(uid: Int): Long? = runCatching {
        val received = TrafficStats.getUidRxBytes(uid)
        val sent = TrafficStats.getUidTxBytes(uid)
        (received + sent).takeIf { received != TrafficStats.UNSUPPORTED.toLong() && sent != TrafficStats.UNSUPPORTED.toLong() }
    }.getOrNull()

    private companion object {
        const val REFRESH_MILLIS = 2_000L
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
