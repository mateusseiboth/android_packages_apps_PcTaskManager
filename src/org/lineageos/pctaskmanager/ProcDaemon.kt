package org.lineageos.pctaskmanager

import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.util.Log
import java.io.IOException
import org.lineageos.pctaskmanager.core.ProcSnapshot

/**
 * pc-procd (daemon/), which reads every process's /proc files for this app: SELinux and MLS keep an app from other
 * processes' /proc. One LIST per connection to /dev/socket/pc_procd; init starts the service when the boot completes.
 */
object ProcDaemon {
    private const val SERVICE = "pc_procd"
    private const val TAG = "PcTaskManager"
    private const val TIMEOUT_MILLIS = 5_000
    private val REQUEST = "LIST\n".toByteArray(Charsets.US_ASCII)

    @Volatile
    private var isReachable = true

    /** The process table, or null when the service cannot be reached or refuses the request. */
    fun fetch(): ProcSnapshot? = try {
        LocalSocket().use { socket ->
            socket.connect(LocalSocketAddress(SERVICE, LocalSocketAddress.Namespace.RESERVED))
            socket.soTimeout = TIMEOUT_MILLIS
            socket.outputStream.write(REQUEST)
            socket.outputStream.flush()
            ProcSnapshot.parse(socket.inputStream)
        }.also { onResult(it) }
    } catch (e: IOException) {
        onResult(null, e)
        null
    }

    /** Logs once when the service stops answering, not on every refresh. */
    private fun onResult(snapshot: ProcSnapshot?, error: IOException? = null) {
        val wasReachable = isReachable
        isReachable = snapshot != null
        if (wasReachable && !isReachable) Log.w(TAG, "The process table service did not answer", error)
    }
}
