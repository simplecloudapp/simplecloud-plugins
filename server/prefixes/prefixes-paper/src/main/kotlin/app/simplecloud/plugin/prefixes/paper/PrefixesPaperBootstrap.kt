package app.simplecloud.plugin.prefixes.paper

import app.simplecloud.plugin.core.paper.command.PaperCloudCommandManager
import app.simplecloud.plugin.core.paper.command.PaperCloudSender
import app.simplecloud.plugin.prefixes.shared.command.PrefixesCommand
import io.papermc.paper.plugin.bootstrap.BootstrapContext
import io.papermc.paper.plugin.bootstrap.PluginBootstrap
import io.papermc.paper.plugin.bootstrap.PluginProviderContext
import org.bukkit.plugin.java.JavaPlugin
import org.incendo.cloud.paper.PaperCommandManager

class PrefixesPaperBootstrap : PluginBootstrap {

    private lateinit var commandManager: PaperCommandManager.Bootstrapped<PaperCloudSender>
    private lateinit var command: PrefixesCommand<PaperCloudSender>

    override fun bootstrap(context: BootstrapContext) {
        commandManager = PaperCloudCommandManager.create(context)
        command = PrefixesCommand(commandManager) { JavaPlugin.getPlugin(PrefixesPaper::class.java).requirePrefixes() }
        command.registerCommands()
    }

    override fun createPlugin(context: PluginProviderContext): JavaPlugin = PrefixesPaper(commandManager, command)
}
