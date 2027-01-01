package org.lineageos.pctaskmanager.core

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream

/**
 * The process table pc-procd serves (daemon/): for each pid, the files it could read (stat, statm, status, cmdline,
 * of which only argv[0]) by name.
 */
class ProcSnapshot(val files: Map<Int, Map<String, String>>) {
    companion object {
        val EMPTY = ProcSnapshot(emptyMap())

        /** The longest file pc-procd sends (its FILE_CAP) and the longest header line. */
        private const val MAX_FILE_BYTES = 16384
        private const val MAX_LINE_BYTES = 64

        /**
         * Reads pc-procd's reply: "pid <pid>" opens a process, "<name> <length>" and that many bytes give one of its
         * files, "end" closes the table. Null when the reply is an error, malformed or cut short.
         */
        fun parse(input: InputStream): ProcSnapshot? = try {
            read(DataInputStream(input.buffered()))
        } catch (_: IOException) {
            null
        }

        private fun read(input: DataInputStream): ProcSnapshot? {
            val table = LinkedHashMap<Int, MutableMap<String, String>>()
            var current: MutableMap<String, String>? = null
            var line = readLine(input)
            while (line != "end") {
                val word = line.substringBefore(' ')
                val value = line.substringAfter(' ', "")
                when (word) {
                    "pid" -> current = value.toIntOrNull()?.let { table.getOrPut(it) { HashMap() } } ?: return null
                    else -> {
                        val process = current ?: return null
                        process[word] = readFile(input, value) ?: return null
                    }
                }
                line = readLine(input)
            }
            return ProcSnapshot(table)
        }

        private fun readFile(input: DataInputStream, length: String): String? {
            val size = length.toIntOrNull()?.takeIf { it in 0..MAX_FILE_BYTES } ?: return null
            return String(ByteArray(size).also { input.readFully(it) }, Charsets.UTF_8)
        }

        /** One header line without its newline; an ERR line, an overlong line or the end of the stream stops the reading. */
        private fun readLine(input: DataInputStream): String {
            val line = ByteArrayOutputStream()
            var byte = input.read()
            while (byte != '\n'.code) {
                if (byte < 0) throw EOFException()
                if (line.size() >= MAX_LINE_BYTES) throw IOException("header line too long")
                line.write(byte)
                byte = input.read()
            }
            return line.toString(Charsets.UTF_8.name()).also { if (it.startsWith("ERR")) throw IOException(it) }
        }
    }
}

/**
 * Processes from pc-procd, everything else (the totals, sysfs) from [files]. Each [listPids] takes a new table, so
 * one refresh reads all its processes from the same moment. A process file pc-procd does not send (io) reads as null,
 * as do all of them while the service cannot be reached: then the list is empty.
 */
class SnapshotProcSource(private val fetch: () -> ProcSnapshot?, private val files: ProcSource) : ProcSource {
    private var snapshot = ProcSnapshot.EMPTY

    override fun listPids(): List<Int> {
        snapshot = fetch() ?: ProcSnapshot.EMPTY
        return snapshot.files.keys.toList()
    }

    override fun read(path: String): String? {
        val match = PROCESS_FILE.matchEntire(path) ?: return files.read(path)
        return snapshot.files[match.groupValues[1].toInt()]?.get(match.groupValues[2])
    }

    private companion object {
        val PROCESS_FILE = Regex("/proc/(\\d+)/(\\w+)")
    }
}
