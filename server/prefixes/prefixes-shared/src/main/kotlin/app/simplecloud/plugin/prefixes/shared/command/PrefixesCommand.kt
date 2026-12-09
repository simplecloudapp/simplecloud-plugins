package app.simplecloud.plugin.prefixes.shared.command

import app.simplecloud.plugin.core.shared.command.CloudSender
import app.simplecloud.plugin.core.shared.command.CommandExceptionHandler
import app.simplecloud.plugin.core.shared.command.HelpPage
import app.simplecloud.plugin.prefixes.shared.Prefixes
import app.simplecloud.plugin.prefixes.shared.utilities.PrefixesPermissions
import org.incendo.cloud.CommandManager

class PrefixesCommand<C : CloudSender>(
    private val manager: CommandManager<C>,
    private val prefixes: () -> Prefixes,
) {

    private val messages get() = prefixes().messages.get()

    fun register() {
        registerCommands()
        registerExceptionHandler()
    }

    fun registerCommands() {
        registerHelp()
        registerReload()
    }

    fun registerExceptionHandler() {
        CommandExceptionHandler(manager, prefixes().messages).register()
    }

    private fun registerHelp() {
        val root = manager.commandBuilder("scprefix").permission(PrefixesPermissions.COMMAND)
        manager.command(root.handler { sendHelp(it.sender()) })
        manager.command(root.literal("help").handler { sendHelp(it.sender()) })
    }

    private fun registerReload() {
        manager.command(
            manager.commandBuilder("scprefix")
                .literal("reload")
                .permission(PrefixesPermissions.RELOAD)
                .handler {
                    val message = if (prefixes().reload()) messages.command.reload.success else messages.command.reload.failed
                    it.sender().sendMessage(messages.msg(message))
                },
        )
    }

    private fun sendHelp(sender: C) {
        val usages = if (sender.hasPermission(PrefixesPermissions.RELOAD)) listOf("help", "reload") else listOf("help")
        sender.sendMessage(messages.msg(messages.command.help.title))
        HelpPage.entries(messages, messages.command.help, "/scprefix", usages).forEach(sender::sendMessage)
    }
}
