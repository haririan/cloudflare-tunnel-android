package io.github.haririan.cftunnel

import android.app.Application
import io.github.haririan.cftunnel.core.Profiles
import io.github.haririan.cftunnel.core.Settings
import io.github.haririan.cftunnel.core.Storage
import io.github.haririan.cftunnel.service.TunnelService

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Storage.init(this)
        Profiles.load()
        Settings.themeFlow.value = Settings.theme
        TunnelService.createChannel(this)
        // If the process was restarted while tunnels should be running, bring them back.
        if (Settings.activeIds.isNotEmpty()) TunnelService.send(this, TunnelService.ACTION_WATCHDOG)
    }
}
