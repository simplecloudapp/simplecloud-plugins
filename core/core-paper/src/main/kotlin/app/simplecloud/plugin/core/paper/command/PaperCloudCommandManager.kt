package app.simplecloud.plugin.core.paper.command

import io.papermc.paper.plugin.bootstrap.BootstrapContext
import org.bukkit.command.PluginIdentifiableCommand
import org.bukkit.plugin.Plugin
import org.incendo.cloud.execution.ExecutionCoordinator
import org.incendo.cloud.paper.PaperCommandManager

/** Creates command managers for Paper plugins. */
object PaperCloudCommandManager {

    /**
     * Creates a [PaperCommandManager] using [PaperCloudSender]s. Must be called in the plugin bootstrap, because a
     * manager created once the Bukkit server exists, from onLoad on, fails on Paper 26.4 in cloud-paper 2.0.1.
     * Commands must be registered in the bootstrap too, since the manager locks registration before plugins are
     * enabled, and [PaperCommandManager.Bootstrapped.onEnable] must be called in onEnable.
     */
    fun create(
        context: BootstrapContext,
        coordinator: ExecutionCoordinator<PaperCloudSender> = ExecutionCoordinator.asyncCoordinator(),
    ): PaperCommandManager.Bootstrapped<PaperCloudSender> = PaperCommandManager.builder(PaperCloudSenderMapper)
        .executionCoordinator(coordinator)
        .buildBootstrapped(context)

    fun unregister(plugin: Plugin, manager: PaperCommandManager<PaperCloudSender>) {
        val knownCommands = plugin.server.commandMap.knownCommands
        val namespace = plugin.pluginMeta.name.lowercase()
        val components = manager.commandTree().rootNodes().mapNotNull { it.component() }
        val labels = components.flatMap { it.aliases() + it.name() }
        labels.forEach { label ->
            val command = knownCommands[label]
            if (command !is PluginIdentifiableCommand || command.plugin == plugin) knownCommands.remove(label)
            knownCommands.remove("$namespace:$label")
        }
    }
}
