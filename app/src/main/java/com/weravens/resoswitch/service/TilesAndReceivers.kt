package com.weravens.resoswitch.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.weravens.resoswitch.ResoSwitchApp
import com.weravens.resoswitch.data.repository.RuntimeStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ResoSwitchTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val app = application as ResoSwitchApp
        val nextEnabled = !app.container.settingsRepository.settings.value.watcherEnabled
        scope.launch {
            app.container.settingsRepository.update { it.copy(watcherEnabled = nextEnabled) }
            if (nextEnabled) {
                runCatching { DynamicResolutionService.start(applicationContext) }
            } else {
                DynamicResolutionService.stop(applicationContext)
                app.container.switcherCoordinator.forceResetNow()
            }
            syncTile(RuntimeStateHolder.state.value.watcherRunning)
        }
    }

    private fun syncTile(forcedEnabled: Boolean? = null) {
        val tile = qsTile ?: return
        val app = application as ResoSwitchApp
        val watcherEnabled = app.container.settingsRepository.settings.value.watcherEnabled
        val watcherRunning = RuntimeStateHolder.state.value.watcherRunning
        val enabled = forcedEnabled ?: watcherRunning
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                enabled -> "Aktif"
                watcherEnabled && !watcherRunning -> "Perlu aktifkan"
                else -> "Nonaktif"
            }
        }
        tile.updateTile()
    }
}

class ResetDisplayTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (RuntimeStateHolder.state.value.activeDynamicProfile != null) "Override aktif" else "Asli"
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val app = application as ResoSwitchApp
        scope.launch {
            app.container.switcherCoordinator.forceResetNow()
            Toast.makeText(applicationContext, "Resolusi dikembalikan ke asli", Toast.LENGTH_SHORT).show()
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? ResoSwitchApp ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.container.settingsRepository.awaitInitialLoad()
                val settings = app.container.settingsRepository.settings.value
                if (settings.resetOnBoot) {
                    app.container.displayController.resetDisplay()
                }
                if (settings.startWatcherOnBoot) {
                    app.container.settingsRepository.update { it.copy(watcherEnabled = true) }
                    DynamicResolutionService.start(context.applicationContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class QuickActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext as? ResoSwitchApp ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent?.action) {
                    ACTION_RESET_NOW -> {
                        app.container.switcherCoordinator.forceResetNow()
                    }
                    ACTION_STOP_SERVICE -> {
                        app.container.settingsRepository.update { it.copy(watcherEnabled = false) }
                        app.container.switcherCoordinator.forceResetNow()
                        DynamicResolutionService.stop(context.applicationContext)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_RESET_NOW = "com.weravens.resoswitch.ACTION_RESET_NOW"
        const val ACTION_STOP_SERVICE = "com.weravens.resoswitch.ACTION_STOP_SERVICE"
    }
}
