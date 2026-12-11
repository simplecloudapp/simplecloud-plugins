package app.simplecloud.plugin.command.bungeecord

import app.simplecloud.core.bungeecord.command.BungeeCloudCommandManager
import app.simplecloud.plugin.command.shared.CommandPlugin
import net.md_5.bungee.api.plugin.Plugin

class BungeeCordPlugin : Plugin() {

    private val plugin = CommandPlugin(dataFolder)

    override fun onEnable() {
        plugin.start(BungeeCloudCommandManager.create(this))
    }

    override fun onDisable() {
        plugin.shutdown()
    }
}
