package org.lineageos.pctaskmanager

import org.lineageos.pctaskmanager.core.ServiceEntry
import org.lineageos.pctaskmanager.core.ServiceParser

/** The services running now, from the activity manager's dump (the app holds DUMP). */
class ServiceReader {
    fun readAll(): List<ServiceEntry> = ServiceParser.parse(SystemDump.read("activity", "services"))
}
