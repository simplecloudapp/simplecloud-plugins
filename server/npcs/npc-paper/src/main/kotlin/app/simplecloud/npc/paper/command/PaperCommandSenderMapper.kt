package app.simplecloud.npc.paper.command

import app.simplecloud.npc.paper.PaperPlugin
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.plugin.java.JavaPlugin
import org.incendo.cloud.SenderMapper

object PaperCommandSenderMapper : SenderMapper<CommandSourceStack, PaperCommandSender> {
    override fun map(base: CommandSourceStack): PaperCommandSender =
        PaperCommandSender(JavaPlugin.getPlugin(PaperPlugin::class.java), base)

    override fun reverse(mapped: PaperCommandSender): CommandSourceStack = mapped.stack
}
