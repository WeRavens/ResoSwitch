package com.weravens.resoswitch.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.weravens.resoswitch.MainActivity
import com.weravens.resoswitch.R
import com.weravens.resoswitch.ResoSwitchApp
import com.weravens.resoswitch.data.model.DetectionMethod
import com.weravens.resoswitch.data.repository.RuntimeStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DynamicResolutionService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null
    @Volatile
    private var isScreenInteractive = true

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val container = (application as ResoSwitchApp).container
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    serviceScope.launch {
                        container.switcherCoordinator.onScreenOff()
                        refreshNotification()
                    }
                }
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    container.switcherCoordinator.invalidateCache()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = powerManager?.isInteractive ?: true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val container = (application as ResoSwitchApp).container
        container.switcherCoordinator.setStateChangedListener {
            refreshNotification()
        }

        RuntimeStateHolder.update { it.copy(watcherRunning = true) }
        startForegroundWithType(buildNotification())
        startPollingLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        RuntimeStateHolder.update { it.copy(watcherRunning = true) }
        if (pollingJob?.isActive != true) {
            startPollingLoop()
        }
        refreshNotification()
        return START_STICKY
    }

    override fun onDestroy() {
        pollingJob?.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        val container = (application as ResoSwitchApp).container
        container.switcherCoordinator.setStateChangedListener(null)
        RuntimeStateHolder.update { it.copy(watcherRunning = false) }
        if (RuntimeStateHolder.state.value.activeDynamicProfile != null) {
            CoroutineScope(Dispatchers.IO).launch {
                container.switcherCoordinator.forceResetNow()
            }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = serviceScope.launch {
            val container = (application as ResoSwitchApp).container
            container.profileRepository.awaitInitialLoad()
            container.settingsRepository.awaitInitialLoad()

            while (isActive) {
                val settings = container.settingsRepository.settings.value
                val shouldPoll = settings.watcherEnabled &&
                    settings.detectionMethod == DetectionMethod.ROOT_POLLING &&
                    isScreenInteractive

                if (shouldPoll) {
                    val fgPkg = container.displayController.getForegroundPackageViaRoot()
                    if (fgPkg != null) {
                        container.switcherCoordinator.onForegroundPackageChanged(fgPkg)
                    }
                    delay(settings.pollingIntervalMs.coerceIn(350L, 3000L))
                } else {
                    delay(800L)
                }
            }
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Pemantau Resolusi Dynamic",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Notifikasi aktif saat ResoSwitch memantau aplikasi foreground."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun startForegroundWithType(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun refreshNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val container = (application as ResoSwitchApp).container
        val snapshot = RuntimeStateHolder.state.value
        val active = snapshot.activeDynamicProfile
        val methodLabel = if (container.settingsRepository.settings.value.detectionMethod == DetectionMethod.ACCESSIBILITY) {
            "Accessibility"
        } else {
            "Root Monitor"
        }

        val contentTitle = if (active != null) {
            "Override aktif: ${active.customWidth}×${active.customHeight}"
        } else {
            "ResoSwitch Watcher aktif"
        }

        val contentText = if (active != null) {
            "Aplikasi: ${active.packageName} ($methodLabel)"
        } else {
            "Mode: $methodLabel • Layar resolusi asli"
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val resetIntent = PendingIntent.getBroadcast(
            this,
            1,
            Intent(this, QuickActionReceiver::class.java).setAction(QuickActionReceiver.ACTION_RESET_NOW),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getBroadcast(
            this,
            2,
            Intent(this, QuickActionReceiver::class.java).setAction(QuickActionReceiver.ACTION_STOP_SERVICE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Reset Resolusi", resetIntent)
            .addAction(0, "Hentikan", stopIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "resoswitch_watcher"
        const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, DynamicResolutionService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, DynamicResolutionService::class.java)
            context.stopService(intent)
        }
    }
}
