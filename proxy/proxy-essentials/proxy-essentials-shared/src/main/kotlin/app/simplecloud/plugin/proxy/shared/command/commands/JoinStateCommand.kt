package app.simplecloud.plugin.proxy.shared.command.commands

import app.simplecloud.api.CloudApi
import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.command.CloudSuggestions
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.plugin.proxy.shared.config.MessageConfig
import app.simplecloud.plugin.proxy.shared.config.ProxyEssentialsConfig
import app.simplecloud.plugin.proxy.shared.joinstate.JoinStateService
import app.simplecloud.plugin.proxy.shared.utilities.CommandPermissions
import app.simplecloud.plugin.proxy.shared.utilities.text.MessageFormatter
import kotlinx.coroutines.future.*
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.incendo.cloud.CommandManager
import org.incendo.cloud.context.CommandContext
import org.incendo.cloud.kotlin.coroutines.extension.suspendingHandler
import org.incendo.cloud.parser.standard.IntegerParser.integerParser
import org.incendo.cloud.parser.standard.StringParser.stringParser
import org.incendo.cloud.permission.Permission
import org.incendo.cloud.suggestion.Suggestion
import org.incendo.cloud.suggestion.SuggestionProvider
import org.slf4j.LoggerFactory
import java.util.concurrent.CompletableFuture

class JoinStateCommand<C : CloudSender>(
    private val api: CloudApi,
    private val config: ConfigurationFactory<ProxyEssentialsConfig>,
    private val messages: ConfigurationFactory<MessageConfig>,
    private val joinStateService: JoinStateService,
    private val formatter: MessageFormatter,
    private val manager: CommandManager<C>,
) {

    private val logger = LoggerFactory.getLogger(JoinStateCommand::class.java)
    private val groupServerIdSuggestions = CloudSuggestions.serverIds<C>(api, "target")
    private val serverIdSuggestions = SuggestionProvider<C> { context, input ->
        if (isPersistentServer(context.get("targetType"))) {
            CompletableFuture.completedFuture(emptyList())
        } else {
            groupServerIdSuggestions.suggestionsFuture(context, input)
        }
    }

    fun register() {
        registerHelp()
        registerList()
        registerInfo()
        registerSet()
    }

    private fun registerHelp() {
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("joinstate")
                .handler { context -> sendHelp(context) }
                .permission(Permission.permission(CommandPermissions.JOINSTATE_HELP))
                .build(),
        )
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("joinstate")
                .literal("help")
                .handler { context -> sendHelp(context) }
                .permission(Permission.permission(CommandPermissions.JOINSTATE_HELP))
                .build(),
        )
    }

    private fun registerList() {
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("joinstate")
                .literal("list")
                .handler { context ->
                    val sender = context.sender()
                    val states = messages.get().command.joinState.list.states
                    sender.sendMessage(formatter.format(states.header))
                    config.get().joinstates.forEach {
                        val state = Placeholder.unparsed("state", it.name)
                        val permission = Placeholder.unparsed("join_permission", it.permission.join.ifBlank { "-" })
                        sender.sendMessage(formatter.format(states.entry, state, permission))
                    }
                }
                .permission(Permission.permission(CommandPermissions.JOINSTATE_INFO))
                .build(),
        )
    }

    private fun registerInfo() {
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("joinstate")
                .literal("info")
                .suspendingHandler { context ->
                    val sender = context.sender()
                    try {
                        sender.sendMessage(
                            formatter.format(messages.get().command.joinState.list.groups.header),
                        )
                        api.group().allGroups.await().forEach {
                            sendState(sender, it.name, joinStateService.getState(it.properties))
                        }
                        api.persistentServer().allPersistentServers.await().forEach {
                            sendState(sender, it.name, joinStateService.getState(it.properties))
                        }
                    } catch (e: Exception) {
                        logger.error("Could not list the join states", e)
                        sender.sendMessage(formatter.format(messages.get().command.failure))
                    }
                }
                .permission(Permission.permission(CommandPermissions.JOINSTATE_INFO))
                .build(),
        )
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("joinstate")
                .literal("info")
                .required("targetType", stringParser(), CloudSuggestions.targetTypes())
                .required("target", stringParser(), CloudSuggestions.targets(api))
                .optional("id", integerParser(1), serverIdSuggestions)
                .suspendingHandler { context ->
                    val sender = context.sender()
                    val targetType = context.get<String>("targetType")
                    val target = context.get<String>("target")
                    val id = context.getOrDefault("id", null as Int?)
                    val messages = messages.get().command
                    try {
                        if (!isTargetTypeValid(targetType)) {
                            sender.sendMessage(formatter.format(messages.invalidTargetType))
                            return@suspendingHandler
                        }

                        if (isPersistentServer(targetType) && id != null) {
                            sender.sendMessage(formatter.format(messages.persistentServerId))
                            return@suspendingHandler
                        }

                        if (!targetExists(targetType, target, id)) {
                            sender.sendMessage(targetNotFound(target, id))
                            return@suspendingHandler
                        }

                        when {
                            isPersistentServer(
                                targetType,
                            ) -> sendState(sender, target, joinStateService.getPersistentServerState(target))

                            id != null -> sendState(
                                sender,
                                "$target-$id",
                                joinStateService.getServiceState(target, id),
                            )

                            else -> sendState(sender, target, joinStateService.getGroupState(target))
                        }
                    } catch (e: Exception) {
                        logger.error("Could not load the join state of '$target'", e)
                        sender.sendMessage(formatter.format(messages.failure))
                    }
                }
                .permission(Permission.permission(CommandPermissions.JOINSTATE_INFO))
                .build(),
        )
    }

    private fun registerSet() {
        manager.command(
            manager.commandBuilder("scproxy")
                .literal("joinstate")
                .literal("set")
                .required("targetType", stringParser(), CloudSuggestions.targetTypes())
                .required("target", stringParser(), CloudSuggestions.targets(api))
                .required(
                    "joinstate",
                    stringParser(),
                    SuggestionProvider.blocking { _, _ ->
                        config.get().joinstates.map { Suggestion.suggestion(it.name) }
                    },
                )
                .optional("id", integerParser(1), serverIdSuggestions)
                .suspendingHandler { context ->
                    val sender = context.sender()
                    val targetType = context.get<String>("targetType")
                    val target = context.get<String>("target")
                    val state = context.get<String>("joinstate")
                    val id = context.getOrDefault("id", null as Int?)
                    val messages = messages.get().command
                    val isGroup = targetType.equals(CloudSuggestions.TARGET_TYPE_GROUP, true) && id == null
                    val updateMessages = if (isGroup) messages.joinState.group else messages.joinState.server

                    if (!isTargetTypeValid(targetType)) {
                        sender.sendMessage(formatter.format(messages.invalidTargetType))
                        return@suspendingHandler
                    }

                    if (isPersistentServer(targetType) && id != null) {
                        sender.sendMessage(formatter.format(messages.persistentServerId))
                        return@suspendingHandler
                    }

                    if (config.get().joinstates.none { it.name == state }) {
                        sender.sendMessage(formatter.format(updateMessages.updateFailure))
                        return@suspendingHandler
                    }

                    try {
                        if (!targetExists(targetType, target, id)) {
                            sender.sendMessage(targetNotFound(target, id))
                            return@suspendingHandler
                        }

                        val unchanged = when {
                            isPersistentServer(
                                targetType,
                            ) -> joinStateService.getPersistentServerState(target) ==
                                state

                            id != null -> joinStateService.getServiceState(target, id) == state

                            else -> joinStateService.hasGroupState(target, state)
                        }
                        if (unchanged) {
                            sender.sendMessage(formatter.format(updateMessages.updateNoChange))
                            return@suspendingHandler
                        }

                        when {
                            isPersistentServer(
                                targetType,
                            ) -> joinStateService.setPersistentServerState(target, state)

                            id != null -> joinStateService.setServiceState(target, id, state)

                            else -> joinStateService.setGroupState(target, state)
                        }
                        sender.sendMessage(formatter.format(updateMessages.updateSuccess))
                    } catch (e: Exception) {
                        logger.error("Could not set the join state of '$target' to '$state'", e)
                        sender.sendMessage(formatter.format(updateMessages.updateFailure))
                    }
                }
                .permission(Permission.permission(CommandPermissions.JOINSTATE_SET))
                .build(),
        )
    }

    private fun sendHelp(context: CommandContext<C>) {
        val sender = context.sender()
        val help = messages.get().command.joinState.help
        val commands = listOf(
            "joinstate list",
            "joinstate info",
            "joinstate info <group|ps> <target> [id]",
            "joinstate set <group|ps> <target> <joinstate> [id]",
        )

        sender.sendMessage(formatter.format(help.header))
        formatter.formatHelp(help, commands).forEach(sender::sendMessage)
    }

    private fun sendState(sender: C, target: String, state: String) {
        val entry = messages.get().command.joinState.list.groups.entry
        sender.sendMessage(
            formatter.format(
                entry,
                Placeholder.unparsed("group", target),
                Placeholder.unparsed("state", state),
            ),
        )
    }

    private suspend fun targetExists(targetType: String, target: String, id: Int?): Boolean = when {
        isPersistentServer(targetType) -> api.persistentServer().findPersistentServerByName(target).await().isPresent
        id != null -> api.server().findServerByNumericalId(target, id).await().isPresent
        else -> api.group().findGroupByName(target).await().isPresent
    }

    private fun targetNotFound(target: String, id: Int?) = formatter.format(
        messages.get().command.targetNotFound,
        Placeholder.unparsed("target", if (id == null) target else "$target-$id"),
    )

    private fun isTargetTypeValid(targetType: String): Boolean = targetType.equals(
        CloudSuggestions.TARGET_TYPE_GROUP,
        true,
    ) || isPersistentServer(targetType)

    private fun isPersistentServer(targetType: String): Boolean = targetType.equals(
        CloudSuggestions.TARGET_TYPE_PERSISTENT_SERVER,
        true,
    )
}
