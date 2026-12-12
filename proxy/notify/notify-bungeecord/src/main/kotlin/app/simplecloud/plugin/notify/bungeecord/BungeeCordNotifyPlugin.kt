package app.simplecloud.plugin.notify.bungeecord

import app.simplecloud.core.bungeecord.command.BungeeCloudCommandManager
import app.simplecloud.plugin.notify.bungeecord.listener.NotifyConnectionListener
import app.simplecloud.plugin.notify.bungeecord.platform.BungeeCordPlatformImpl
import app.simplecloud.plugin.notify.shared.NotifyPlugin
import net.md_5.bungee.api.plugin.Plugin

class BungeeCordNotifyPlugin : Plugin() {

    private val notify = NotifyPlugin(BungeeCordPlatformImpl(this))

    override fun onEnable() {
        notify.start(BungeeCloudCommandManager.create(this))
        proxy.pluginManager.registerListener(this, NotifyConnectionListener(notify))
    }

    override fun onDisable() {
        notify.shutdown()
    }
}
