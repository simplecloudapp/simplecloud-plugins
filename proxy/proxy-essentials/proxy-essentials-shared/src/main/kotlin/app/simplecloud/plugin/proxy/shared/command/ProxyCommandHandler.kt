package app.simplecloud.plugin.proxy.shared.command

import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.command.CommandExceptionHandler
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.plugin.proxy.shared.config.MessageConfig
import app.simplecloud.plugin.proxy.shared.utilities.CommandPermissions
import app.simplecloud.plugin.proxy.shared.utilities.text.MessageFormatter
import org.incendo.cloud.CommandManager
import org.incendo.cloud.context.CommandContext
import org.incendo.cloud.permission.Permission

class ProxyCommandHandler<C : CloudSender>(
    private val messages: ConfigurationFactory<MessageConfig>,
    private val formatter: MessageFormatter,
    private val manager: CommandManager<C>,
) {

    fun register() {
        manager.command(
            manager.commandBuilder("scproxy")
                .handler { context -> sendHelp(context) }
                .permission(Permission.permission(CommandPermissions.HELP))
                .build(),
        )
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("help")
                .handler { context -> sendHelp(context) }
                .permission(Permission.permission(CommandPermissions.HELP))
                .build(),
        )
        CommandExceptionHandler(manager, messages).register()
    }

    private fun sendHelp(context: CommandContext<C>) {
        val sender = context.sender()
        val help = messages.get().command.help
        val entries = listOf(
            "joinstate list" to CommandPermissions.JOINSTATE_INFO,
            "joinstate info" to CommandPermissions.JOINSTATE_INFO,
            "joinstate info <group|ps> <target> [id]" to CommandPermissions.JOINSTATE_INFO,
            "joinstate set <group|ps> <target> <joinstate> [id]" to CommandPermissions.JOINSTATE_SET,
            "layout info [group]" to CommandPermissions.LAYOUT_INFO,
            "layout set <group> <layout>" to CommandPermissions.LAYOUT_SET,
        ).filter { (_, permission) -> sender.hasPermission(permission) }

        sender.sendMessage(formatter.format(help.header))
        formatter.formatHelp(help, entries.map { it.first }).forEach(sender::sendMessage)
    }
}
