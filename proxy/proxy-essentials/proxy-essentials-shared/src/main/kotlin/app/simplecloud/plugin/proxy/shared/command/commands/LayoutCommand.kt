package app.simplecloud.plugin.proxy.shared.command.commands

import app.simplecloud.api.CloudApi
import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.command.CloudSuggestions
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.plugin.proxy.shared.config.MessageConfig
import app.simplecloud.plugin.proxy.shared.config.ProxyEssentialsConfig
import app.simplecloud.plugin.proxy.shared.joinstate.JoinStateService
import app.simplecloud.plugin.proxy.shared.layout.LayoutRepository
import app.simplecloud.plugin.proxy.shared.layout.LayoutService
import app.simplecloud.plugin.proxy.shared.utilities.CommandPermissions
import app.simplecloud.plugin.proxy.shared.utilities.text.MessageFormatter
import kotlinx.coroutines.future.*
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.incendo.cloud.CommandManager
import org.incendo.cloud.context.CommandContext
import org.incendo.cloud.kotlin.coroutines.extension.suspendingHandler
import org.incendo.cloud.parser.standard.StringParser.stringParser
import org.incendo.cloud.permission.Permission
import org.incendo.cloud.suggestion.Suggestion
import org.incendo.cloud.suggestion.SuggestionProvider
import org.slf4j.LoggerFactory

class LayoutCommand<C : CloudSender>(
    private val api: CloudApi,
    private val config: ConfigurationFactory<ProxyEssentialsConfig>,
    private val messages: ConfigurationFactory<MessageConfig>,
    private val joinStateService: JoinStateService,
    private val layoutService: LayoutService,
    private val layoutRepository: LayoutRepository,
    private val formatter: MessageFormatter,
    private val manager: CommandManager<C>,
) {

    private val logger = LoggerFactory.getLogger(LayoutCommand::class.java)

    fun register() {
        registerHelp()
        registerInfo()
        registerSet()
    }

    private fun registerHelp() {
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("layout")
                .handler { context -> sendHelp(context) }
                .permission(Permission.permission(CommandPermissions.LAYOUT_HELP))
                .build(),
        )
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("layout")
                .literal("help")
                .handler { context -> sendHelp(context) }
                .permission(Permission.permission(CommandPermissions.LAYOUT_HELP))
                .build(),
        )
    }

    private fun registerInfo() {
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("layout")
                .literal("info")
                .handler { context -> sendInfo(context.sender(), "default", config.get().initialLayout) }
                .permission(Permission.permission(CommandPermissions.LAYOUT_INFO))
                .build(),
        )
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("layout")
                .literal("info")
                .required("group", stringParser(), CloudSuggestions.groups(api))
                .suspendingHandler { context ->
                    val sender = context.sender()
                    val groupName = context.get<String>("group")
                    try {
                        if (!groupExists(groupName)) {
                            sender.sendMessage(groupNotFound(groupName))
                            return@suspendingHandler
                        }

                        val config = config.get()
                        val state = joinStateService.getGroupState(groupName)
                        val forcedLayout = config.joinstates.find { it.name == state }?.forcedMotdLayout
                        val layout =
                            forcedLayout ?: layoutService.getGroupLayout(groupName) ?: config.initialLayout
                        sendInfo(sender, groupName, layout)
                    } catch (e: Exception) {
                        logger.error("Could not load the layout of group '$groupName'", e)
                        sender.sendMessage(formatter.format(messages.get().command.failure))
                    }
                }
                .permission(Permission.permission(CommandPermissions.LAYOUT_INFO))
                .build(),
        )
    }

    private fun registerSet() {
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("layout")
                .literal("set")
                .required("group", stringParser(), CloudSuggestions.groups(api))
                .required(
                    "layout",
                    stringParser(),
                    SuggestionProvider.blocking { _, _ ->
                        layoutRepository.getNames().map { Suggestion.suggestion(it) }
                    },
                )
                .suspendingHandler { context ->
                    val sender = context.sender()
                    val groupName = context.get<String>("group")
                    val layout = context.get<String>("layout")
                    val messages = messages.get().command.layout.set

                    if (layoutRepository.find(layout) == null) {
                        sender.sendMessage(formatter.format(messages.updateFailure))
                        return@suspendingHandler
                    }

                    try {
                        if (!groupExists(groupName)) {
                            sender.sendMessage(groupNotFound(groupName))
                            return@suspendingHandler
                        }

                        if (layoutService.getGroupLayout(groupName) == layout) {
                            sender.sendMessage(formatter.format(messages.updateNoChange))
                            return@suspendingHandler
                        }

                        layoutService.setGroupLayout(groupName, layout)
                        sender.sendMessage(formatter.format(messages.updateSuccess))
                    } catch (e: Exception) {
                        logger.error("Could not set the layout of group '$groupName' to '$layout'", e)
                        sender.sendMessage(formatter.format(messages.updateFailure))
                    }
                }
                .permission(Permission.permission(CommandPermissions.LAYOUT_SET))
                .build(),
        )
    }

    private fun sendHelp(context: CommandContext<C>) {
        val sender = context.sender()
        val help = messages.get().command.layout.help
        val commands = listOf(
            "layout info [group]",
            "layout set <group> <layout>",
        )

        sender.sendMessage(formatter.format(help.header))
        formatter.formatHelp(help, commands).forEach(sender::sendMessage)
    }

    private suspend fun groupExists(groupName: String): Boolean = api.group().findGroupByName(groupName).await().isPresent

    private fun groupNotFound(groupName: String) = formatter.format(
        messages.get().command.targetNotFound,
        Placeholder.unparsed("target", groupName),
    )

    private fun sendInfo(sender: C, groupName: String, layout: String) {
        val info = messages.get().command.layout.info
        sender.sendMessage(formatter.format(info.header, Placeholder.unparsed("group", groupName)))
        sender.sendMessage(formatter.format(info.entry, Placeholder.unparsed("layout", layout)))
    }
}
