package app.simplecloud.plugin.command.shared.command.commands

import app.simplecloud.api.CloudApi
import app.simplecloud.api.group.GroupServerType
import app.simplecloud.core.shared.adventure.miniMessage
import app.simplecloud.core.shared.adventure.tags
import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.command.CloudSuggestions
import app.simplecloud.core.shared.controller.ApiUtils
import app.simplecloud.core.shared.controller.getDisplayName
import app.simplecloud.core.shared.controller.isRunning
import app.simplecloud.plugin.command.shared.CommandPlugin
import app.simplecloud.plugin.command.shared.utilities.CommandPermissions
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
    private val plugin: CommandPlugin,
    private val manager: CommandManager<C>,
) {

    fun register() {
        registerAll()
        registerTarget("group", CloudSuggestions.serverGroups(api)) { sender, name -> findGroup(sender, name) }
        registerTarget("ps", CloudSuggestions.persistentServers(api)) { sender, name -> findPersistentServer(sender, name) }
        registerTarget("server", CloudSuggestions.servers(api)) { sender, name -> findServer(sender, name) }
    }

    private fun registerAll() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("broadcast")
                .literal("all")
                .required("message", stringParser(StringMode.GREEDY))
                .suspendingHandler(plugin.scope) { context ->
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

    private fun registerTarget(
        literal: String,
        suggestions: SuggestionProvider<C>,
        find: suspend (C, String) -> Pair<String, Audience>?,
    ) {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("broadcast")
                .literal(literal)
                .required("target", stringParser(), suggestions)
                .required("message", stringParser(StringMode.GREEDY))
                .suspendingHandler(plugin.scope) { context ->
                    val sender = context.sender()
                    val message = context.get<String>("message")
                    if (isEmpty(sender, message)) return@suspendingHandler
                    val (name, audience) = find(sender, context.get("target")) ?: return@suspendingHandler
                    broadcast(sender, message, name, audience)
                }
                .permission(Permission.permission(CommandPermissions.BROADCAST))
                .build(),
        )
    }

    private fun isEmpty(sender: C, message: String): Boolean {
        if (message.isNotBlank()) return false
        val messages = plugin.config
        sender.sendMessage(messages.msg(messages.command.broadcast.messageEmpty))
        return true
    }

    private fun broadcast(sender: C, message: String, target: String, audience: Audience) {
        val messages = plugin.config
        audience.sendMessage(miniMessage.deserialize(message))
        sender.sendMessage(messages.msg(messages.command.broadcast.success, tags("target" to target)))
    }

    private suspend fun findGroup(sender: C, name: String): Pair<String, Audience>? {
        val group = ApiUtils.findGroup(api, name)
        if (group == null) {
            val messages = plugin.config
            sender.sendMessage(messages.msg(messages.command.group.error.notFound, tags("group" to name)))
            return null
        }
        return "group ${group.name}" to api.audience().group(group)
    }

    private suspend fun findPersistentServer(sender: C, name: String): Pair<String, Audience>? {
        val persistentServer = ApiUtils.findPersistentServer(api, name)
        if (persistentServer == null) {
            val messages = plugin.config
            sender.sendMessage(messages.msg(messages.command.persistentServer.error.notFound, tags("server" to name)))
            return null
        }
        return "persistent server ${persistentServer.name}" to api.audience().persistentServer(persistentServer)
    }

    private suspend fun findServer(sender: C, name: String): Pair<String, Audience>? {
        val messages = plugin.config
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
