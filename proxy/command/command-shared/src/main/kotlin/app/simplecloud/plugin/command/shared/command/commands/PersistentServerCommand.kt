package app.simplecloud.plugin.command.shared.command.commands

import app.simplecloud.api.CloudApi
import app.simplecloud.api.persistentserver.UpdatePersistentServerRequest
import app.simplecloud.core.shared.adventure.tags
import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.command.CloudSuggestions
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.core.shared.controller.ApiUtils
import app.simplecloud.core.shared.controller.isStopped
import app.simplecloud.plugin.command.shared.config.MessageConfig
import app.simplecloud.plugin.command.shared.utilities.CommandPermissions
import app.simplecloud.plugin.command.shared.utilities.Formatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.future.*
import org.incendo.cloud.CommandManager
import org.incendo.cloud.kotlin.coroutines.extension.suspendingHandler
import org.incendo.cloud.parser.standard.StringParser.stringParser
import org.incendo.cloud.permission.Permission

class PersistentServerCommand<C : CloudSender>(
    private val api: CloudApi,
    private val configuration: ConfigurationFactory<MessageConfig>,
    private val scope: CoroutineScope,
    private val manager: CommandManager<C>,
) {

    fun register() {
        registerList()
        registerInfo()
        registerActivation("enable", true, CommandPermissions.PERSISTENT_SERVER_ENABLE)
        registerActivation("disable", false, CommandPermissions.PERSISTENT_SERVER_DISABLE)
    }

    private fun registerList() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("ps")
                .literal("list")
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val messages = configuration.get()
                    val persistentServers = api.persistentServer().allPersistentServers.await()
                    if (persistentServers.isEmpty()) {
                        sender.sendMessage(messages.msg(messages.command.persistentServer.list.empty))
                        return@suspendingHandler
                    }
                    val runningServers = api.server().allServers.await()
                        .filter { it.persistentServerId != null && !it.isStopped() }
                        .associateBy { it.persistentServerId }
                    sender.sendMessage(messages.msg(messages.command.persistentServer.list.title, tags("count" to persistentServers.size)))
                    persistentServers.sortedBy { it.name.lowercase() }.forEach { persistentServer ->
                        val server = runningServers[persistentServer.persistentServerId]
                        val value = when {
                            server != null ->
                                "${Formatter.players(messages.format, server.playerCount, server.maxPlayers)}, " +
                                    Formatter.pretty(server.state)

                            persistentServer.isActive() == false -> "Disabled"

                            else -> "Offline"
                        }
                        sender.sendMessage(
                            messages.msg(
                                messages.command.persistentServer.list.entry,
                                tags("server" to persistentServer.name, "value" to value),
                            ),
                        )
                    }
                }
                .permission(Permission.permission(CommandPermissions.PERSISTENT_SERVER_LIST))
                .build(),
        )
    }

    private fun registerInfo() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("ps")
                .literal("info")
                .required("name", stringParser(), CloudSuggestions.persistentServers(api))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val name = context.get<String>("name")
                    val messages = configuration.get()
                    val persistentServer = ApiUtils.findPersistentServer(api, name)
                    if (persistentServer == null) {
                        sender.sendMessage(messages.msg(messages.command.persistentServer.error.notFound, tags("server" to name)))
                        return@suspendingHandler
                    }

                    val server = ApiUtils.findRunningServer(api, persistentServer)
                    val state = if (server == null) "Offline" else Formatter.pretty(server.state)
                    sender.sendMessage(messages.msg(messages.command.persistentServer.info.title, tags("server" to persistentServer.name)))
                    listOf<Pair<String, Any?>>(
                        "Type" to Formatter.pretty(persistentServer.type),
                        "State" to state,
                        "Active" to Formatter.yesNo(messages.format, persistentServer.isActive()),
                        "Priority" to (persistentServer.priority ?: messages.format.empty),
                        "Tags" to persistentServer.tags.orEmpty().joinToString(", ").ifEmpty { messages.format.empty },
                        "Players" to Formatter.players(messages.format, persistentServer.playerCount, persistentServer.maxPlayers),
                        "Memory" to Formatter.memory(messages.format, persistentServer.minMemory, persistentServer.maxMemory),
                        "Serverhost" to (persistentServer.serverhostId ?: messages.format.empty),
                        "Uptime" to if (server == null) messages.format.empty else Formatter.since(messages.format, server.createdAt()),
                    ).forEach { (key, value) ->
                        sender.sendMessage(messages.msg(messages.command.persistentServer.info.entry, tags("key" to key, "value" to value)))
                    }
                }
                .permission(Permission.permission(CommandPermissions.PERSISTENT_SERVER_INFO))
                .build(),
        )
    }

    private fun registerActivation(literal: String, active: Boolean, permission: String) {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("ps")
                .literal(literal)
                .required("name", stringParser(), CloudSuggestions.persistentServers(api))
                .suspendingHandler(scope) { context ->
                    setActive(context.sender(), context.get("name"), active)
                }
                .permission(Permission.permission(permission))
                .build(),
        )
    }

    private suspend fun setActive(sender: C, name: String, active: Boolean) {
        val messages = configuration.get()
        val activation = messages.command.persistentServer.activation
        val persistentServer = ApiUtils.findPersistentServer(api, name)
        if (persistentServer == null) {
            sender.sendMessage(messages.msg(messages.command.persistentServer.error.notFound, tags("server" to name)))
            return
        }
        val serverTags = tags("server" to persistentServer.name)
        if (persistentServer.isActive() == active) {
            val message = if (active) activation.alreadyEnabled else activation.alreadyDisabled
            sender.sendMessage(messages.msg(message, serverTags))
            return
        }
        val request = UpdatePersistentServerRequest.builder().active(active).build()
        api.persistentServer().updatePersistentServer(persistentServer.persistentServerId, request).await()
        sender.sendMessage(messages.msg(if (active) activation.enabled else activation.disabled, serverTags))
    }
}
