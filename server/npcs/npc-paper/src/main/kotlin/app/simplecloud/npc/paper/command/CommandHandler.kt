package app.simplecloud.npc.paper.command

import app.simplecloud.npc.common.command.NpcCommandExceptionHandler
import app.simplecloud.npc.common.command.NpcCommandRegistrar
import app.simplecloud.npc.common.plugin.NpcPluginContext
import io.papermc.paper.plugin.bootstrap.BootstrapContext
import org.bukkit.command.PluginIdentifiableCommand
import org.bukkit.plugin.Plugin
import org.incendo.cloud.annotations.AnnotationParser
import org.incendo.cloud.brigadier.BrigadierSetting
import org.incendo.cloud.execution.ExecutionCoordinator
import org.incendo.cloud.paper.PaperCommandManager
import org.incendo.cloud.parser.standard.StringParser

class CommandHandler(
    bootstrapContext: BootstrapContext,
    private val context: () -> NpcPluginContext,
) {
    private val commandManager = PaperCommandManager
        .builder(PaperCommandSenderMapper)
        .executionCoordinator(ExecutionCoordinator.simpleCoordinator())
        .buildBootstrapped(bootstrapContext)

    private val annotationParser = AnnotationParser(commandManager, PaperCommandSender::class.java)

    fun parseCommands() {
        commandManager.parserRegistry().registerNamedParser(
            "greedyString",
            StringParser.greedyStringParser(),
        )

        commandManager.brigadierManager().settings().set(BrigadierSetting.FORCE_EXECUTABLE, true)

        NpcCommandExceptionHandler.registerTo(commandManager)
        annotationParser.parse(NpcCommandRegistrar.commands<PaperCommandSender>(context))
    }

    fun onEnable() {
        commandManager.onEnable()
    }

    fun onDisable(plugin: Plugin) {
        val knownCommands = plugin.server.commandMap.knownCommands
        val namespace = plugin.pluginMeta.name.lowercase()
        val components = commandManager.commandTree().rootNodes().mapNotNull { it.component() }
        val labels = components.flatMap { it.aliases() + it.name() }
        labels.forEach { label ->
            val command = knownCommands[label]
            if (command !is PluginIdentifiableCommand || command.plugin == plugin) knownCommands.remove(label)
            knownCommands.remove("$namespace:$label")
        }
    }
}
