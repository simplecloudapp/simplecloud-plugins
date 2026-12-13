package app.simplecloud.npc.paper

import app.simplecloud.npc.paper.command.CommandHandler
import io.papermc.paper.plugin.bootstrap.BootstrapContext
import io.papermc.paper.plugin.bootstrap.PluginBootstrap
import io.papermc.paper.plugin.bootstrap.PluginProviderContext
import org.bukkit.plugin.java.JavaPlugin

class PaperBootstrap : PluginBootstrap {

    private lateinit var commandHandler: CommandHandler

    override fun bootstrap(context: BootstrapContext) {
        commandHandler = CommandHandler(context) {
            JavaPlugin.getPlugin(PaperPlugin::class.java).requirePluginContext()
        }
        commandHandler.parseCommands()
    }

    override fun createPlugin(context: PluginProviderContext): JavaPlugin = PaperPlugin(commandHandler)
}
