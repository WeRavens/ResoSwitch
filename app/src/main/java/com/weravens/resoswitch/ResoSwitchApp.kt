package com.weravens.resoswitch

import android.app.Application
import com.topjohnwu.superuser.Shell
import com.weravens.resoswitch.data.repository.AppCatalogRepository
import com.weravens.resoswitch.data.repository.ProfileRepository
import com.weravens.resoswitch.data.repository.SettingsRepository
import com.weravens.resoswitch.root.DisplayController
import com.weravens.resoswitch.root.NativeDownscaleEngine
import com.weravens.resoswitch.root.RootShell
import com.weravens.resoswitch.service.DisplaySwitcherCoordinator

class AppContainer(app: Application) {
    val rootShell = RootShell()
    val displayController = DisplayController(rootShell)
    val nativeDownscaleEngine = NativeDownscaleEngine(rootShell, displayController)
    val profileRepository = ProfileRepository(app)
    val settingsRepository = SettingsRepository(app)
    val appCatalogRepository = AppCatalogRepository(app)
    val switcherCoordinator = DisplaySwitcherCoordinator(
        context = app,
        displayController = displayController,
        profileRepository = profileRepository,
        settingsRepository = settingsRepository
    )
}

class ResoSwitchApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Shell.enableVerboseLogging = BuildConfig.DEBUG
        Shell.setDefaultBuilder(
            Shell.Builder.create()
                .setTimeout(10)
        )
        container = AppContainer(this)
    }

    companion object {
        fun containerFrom(application: Application): AppContainer {
            return (application as ResoSwitchApp).container
        }
    }
}
