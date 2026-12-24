package com.weravens.resoswitch.root

import android.os.Build
import com.topjohnwu.superuser.Shell
import com.weravens.resoswitch.data.model.CommandLogEntry
import com.weravens.resoswitch.data.model.RootStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class ShellResult(
    val exitCode: Int,
    val out: List<String>,
    val err: List<String>
) {
    val isSuccess: Boolean get() = exitCode == 0
    val outText: String get() = out.joinToString("\n")
    val errText: String get() = err.joinToString("\n")
}

class RootShell {
    private val maxLogEntries = 100
    private val logLock = Any()
    private val _logs = MutableStateFlow<List<CommandLogEntry>>(emptyList())
    val logs: StateFlow<List<CommandLogEntry>> = _logs.asStateFlow()

    suspend fun checkRootStatus(forceRefresh: Boolean = false): RootStatus = withContext(Dispatchers.IO) {
        if (forceRefresh) {
            runCatching { Shell.getCachedShell()?.close() }
        }

        val shell = runCatching { Shell.getShell() }.getOrNull()
        val isRoot = shell?.isRoot == true
        if (!isRoot) {
            appendLog(
                command = "su (checkRootStatus)",
                exitCode = -1,
                output = "",
                error = "Akses root belum diberikan atau su tidak tersedia."
            )
            return@withContext RootStatus(
                isGranted = false,
                suVersion = "Akses ditolak / belum diizinkan",
                managerHint = "Izinkan di KernelSU / Magisk / APatch",
                androidRelease = Build.VERSION.RELEASE ?: "",
                sdkInt = Build.VERSION.SDK_INT
            )
        }

        val infoResult = exec(
            command = "su -v 2>&1; echo '---KSUD---'; ksud -V 2>/dev/null || true; echo '---BIN---'; which ksud magisk apd 2>/dev/null || true",
            silent = true
        )
        val combined = (infoResult.out + infoResult.err).joinToString("\n")
        val lines = infoResult.out.map { it.trim() }.filter { it.isNotEmpty() }
        val suVerLine = lines.firstOrNull { it != "---KSUD---" && it != "---BIN---" } ?: "Root aktif"
        val lower = combined.lowercase()

        val managerHint = when {
            lower.contains("kernelsu") || lower.contains("ksud") -> "KernelSU"
            lower.contains("apatch") || lower.contains("/apd") -> "APatch"
            lower.contains("magisk") -> "Magisk"
            else -> "Root (su)"
        }

        RootStatus(
            isGranted = true,
            suVersion = suVerLine,
            managerHint = managerHint,
            androidRelease = Build.VERSION.RELEASE ?: "",
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    suspend fun exec(command: String, silent: Boolean = false): ShellResult = withContext(Dispatchers.IO) {
        val result = runCatching {
            val out = ArrayList<String>()
            val err = ArrayList<String>()
            val raw = Shell.cmd(command).to(out, err).exec()
            ShellResult(raw.code, out, err)
        }.getOrElse { throwable ->
            ShellResult(-1, emptyList(), listOf(throwable.message ?: "Shell execution error"))
        }

        if (!silent) {
            appendLog(
                command = command,
                exitCode = result.exitCode,
                output = result.outText,
                error = result.errText
            )
        }
        result
    }

    suspend fun execBatch(commands: List<String>, silent: Boolean = false): ShellResult = withContext(Dispatchers.IO) {
        if (commands.isEmpty()) return@withContext ShellResult(0, emptyList(), emptyList())
        val result = runCatching {
            val out = ArrayList<String>()
            val err = ArrayList<String>()
            val raw = Shell.cmd(*commands.toTypedArray()).to(out, err).exec()
            ShellResult(raw.code, out, err)
        }.getOrElse { throwable ->
            ShellResult(-1, emptyList(), listOf(throwable.message ?: "Batch shell execution error"))
        }

        if (!silent) {
            appendLog(
                command = commands.joinToString(" && "),
                exitCode = result.exitCode,
                output = result.outText,
                error = result.errText
            )
        }
        result
    }

    fun clearLogs() {
        synchronized(logLock) {
            _logs.value = emptyList()
        }
    }

    private fun appendLog(command: String, exitCode: Int, output: String, error: String) {
        val entry = CommandLogEntry(
            timestampMillis = System.currentTimeMillis(),
            command = command.take(500),
            exitCode = exitCode,
            output = output.trim().take(1200),
            error = error.trim().take(800)
        )
        synchronized(logLock) {
            val updated = ArrayList<CommandLogEntry>(minOf(_logs.value.size + 1, maxLogEntries))
            updated.add(entry)
            updated.addAll(_logs.value.take(maxLogEntries - 1))
            _logs.value = updated
        }
    }
}
