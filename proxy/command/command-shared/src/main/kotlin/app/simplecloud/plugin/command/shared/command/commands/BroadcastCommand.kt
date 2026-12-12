package app.simplecloud.plugin.command.shared.command.commands

import app.simplecloud.api.CloudApi
import app.simplecloud.api.group.GroupServerType
import app.simplecloud.core.shared.adventure.miniMessage
import app.simplecloud.core.shared.adventure.tags
import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.command.CloudSuggestions
import app.simplecloud.core.shared.command.CloudSuggestions.TARGET_TYPE_GROUP
import app.simplecloud.core.shared.command.CloudSuggestions.TARGET_TYPE_PERSISTENT_SERVER
import app.simplecloud.core.shared.command.CloudSuggestions.TARGET_TYPE_SERVER
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.core.shared.controller.ApiUtils
import app.simplecloud.core.shared.controller.getDisplayName
import app.simplecloud.core.shared.controller.isRunning
import app.simplecloud.plugin.command.shared.config.MessageConfig
import app.simplecloud.plugin.command.shared.utilities.CommandPermissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.future.*
import net.kyori.adventure.audience.Audience
import org.incendo.cloud.CommandManager
import org.incendo.cloud.kotlin.coroutines.extension.suspendingHandler
import org.incendo.cloud.parser.standard.StringParser.StringMode
import org.incendo.cloud.parser.standard.StringParser.stringParser
import org.incendo.cloud.permission.Permission
import org.incendo.cloud.suggestion.SuggestionProvider

class BroadcastCommand<C : CloudSender>(
    private val api: CloudApi,
    private val configuration: ConfigurationFactory<MessageConfig>,
    private val scope: CoroutineScope,
    private val manager: CommandManager<C>,
) {

    fun register() {
        registerAll()
        registerTarget(TARGET_TYPE_GROUP, CloudSuggestions.serverGroups(api))
        registerTarget(TARGET_TYPE_PERSISTENT_SERVER, CloudSuggestions.persistentServers(api))
        registerTarget(TARGET_TYPE_SERVER, CloudSuggestions.servers(api))
    }

    private fun registerAll() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("broadcast")
                .literal("all")
                .required("message", stringParser(StringMode.GREEDY))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val message = context.get<String>("message")
                    if (isEmpty(sender, message)) return@suspendingHandler
                    val groups = api.group().allGroups.await().filter { it.type == GroupServerType.SERVER }
                    val persistentServers = api.persistentServer().allPersistentServers.await().filter { it.type == GroupServerType.SERVER }
                    val audiences = groups.map { api.audience().group(it) } + persistentServers.map { api.audience().persistentServer(it) }
                    broadcast(sender, message, "all players", Audience.audience(audiences))
                }
                .permission(Permission.permission(CommandPermissions.BROADCAST))
                .build(),
        )
    }

    private fun registerTarget(type: String, suggestions: SuggestionProvider<C>) {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("broadcast")
                .literal(type)
                .required("target", stringParser(), suggestions)
                .required("message", stringParser(StringMode.GREEDY))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val message = context.get<String>("message")
                    if (isEmpty(sender, message)) return@suspendingHandler
                    val (name, audience) = findTarget(sender, type, context.get("target")) ?: return@suspendingHandler
                    broadcast(sender, message, name, audience)
                }
                .permission(Permission.permission(CommandPermissions.BROADCAST))
                .build(),
        )
    }

    private fun isEmpty(sender: C, message: String): Boolean {
        if (message.isNotBlank()) return false
        val messages = configuration.get()
        sender.sendMessage(messages.msg(messages.command.broadcast.messageEmpty))
        return true
    }

    private fun broadcast(sender: C, message: String, target: String, audience: Audience) {
        val messages = configuration.get()
        audience.sendMessage(miniMessage.deserialize(message))
        sender.sendMessage(messages.msg(messages.command.broadcast.success, tags("target" to target)))
    }

    private suspend fun findTarget(sender: C, type: String, name: String): Pair<String, Audience>? = when (type) {
        TARGET_TYPE_GROUP -> findGroup(sender, name)
        TARGET_TYPE_PERSISTENT_SERVER -> findPersistentServer(sender, name)
        else -> findServer(sender, name)
    }

    private suspend fun findGroup(sender: C, name: String): Pair<String, Audience>? {
        val group = ApiUtils.findGroup(api, name)
        if (group == null) {
            val messages = configuration.get()
            sender.sendMessage(messages.msg(messages.command.group.error.notFound, tags("group" to name)))
            return null
        }
        return "group ${group.name}" to api.audience().group(group)
    }

    private suspend fun findPersistentServer(sender: C, name: String): Pair<String, Audience>? {
        val persistentServer = ApiUtils.findPersistentServer(api, name)
        if (persistentServer == null) {
            val messages = configuration.get()
            sender.sendMessage(messages.msg(messages.command.persistentServer.error.notFound, tags("server" to name)))
            return null
        }
        return "persistent server ${persistentServer.name}" to api.audience().persistentServer(persistentServer)
    }

    private suspend fun findServer(sender: C, name: String): Pair<String, Audience>? {
        val messages = configuration.get()
        val server = ApiUtils.findServer(api, name)
        if (server == null) {
            sender.sendMessage(messages.msg(messages.command.server.error.notFound, tags("server" to name)))
            return null
        }
        if (!server.isRunning()) {
            sender.sendMessage(messages.msg(messages.command.server.error.notRunning, tags("server" to server.getDisplayName())))
            return null
        }
        return "server ${server.getDisplayName()}" to api.audience().server(server)
    }
}
