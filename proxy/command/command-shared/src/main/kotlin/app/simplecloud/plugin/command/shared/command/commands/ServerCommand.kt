package app.simplecloud.plugin.command.shared.command.commands

import app.simplecloud.api.CloudApi
import app.simplecloud.api.group.Group
import app.simplecloud.api.server.Server
import app.simplecloud.core.shared.adventure.tags
import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.command.CloudSuggestions
import app.simplecloud.core.shared.command.ListPage
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.core.shared.controller.ApiUtils
import app.simplecloud.core.shared.controller.getDisplayName
import app.simplecloud.core.shared.controller.isRunning
import app.simplecloud.core.shared.controller.isStopped
import app.simplecloud.plugin.command.shared.config.MessageConfig
import app.simplecloud.plugin.command.shared.utilities.CommandPermissions
import app.simplecloud.plugin.command.shared.utilities.Formatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.future.*
import org.incendo.cloud.CommandManager
import org.incendo.cloud.kotlin.coroutines.extension.suspendingHandler
import org.incendo.cloud.parser.standard.IntegerParser.integerParser
import org.incendo.cloud.parser.standard.StringParser.StringMode
import org.incendo.cloud.parser.standard.StringParser.stringParser
import org.incendo.cloud.permission.Permission

class ServerCommand<C : CloudSender>(
    private val api: CloudApi,
    private val configuration: ConfigurationFactory<MessageConfig>,
    private val scope: CoroutineScope,
    private val manager: CommandManager<C>,
) {

    fun register() {
        registerList()
        registerInfo()
        registerStart()
        registerStop()
        registerCommand()
        registerWorkflow()
    }

    private fun registerList() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("server")
                .literal("list")
                .optional("group", stringParser(), CloudSuggestions.groups(api))
                .optional("page", integerParser(1))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val groupArgument = context.getOrDefault("group", null as String?)
                    val isPage = isPageArgument(groupArgument)
                    val groupName = if (isPage) null else groupArgument
                    val requestedPage = if (isPage) groupArgument?.toIntOrNull() ?: 1 else context.getOrDefault("page", 1)
                    val messages = configuration.get()
                    val servers = if (groupName == null) {
                        api.server().allServers.await().filter { !it.isStopped() }
                    } else {
                        val group = findGroup(sender, groupName) ?: return@suspendingHandler
                        api.server().getServersByGroup(group.name).await().filter { !it.isStopped() }
                    }
                    if (servers.isEmpty()) {
                        sender.sendMessage(messages.msg(messages.command.server.list.empty))
                        return@suspendingHandler
                    }
                    val pages = ListPage.count(servers.size)
                    val page = requestedPage.coerceIn(1, pages)
                    sender.sendMessage(messages.msg(messages.command.server.list.title, tags("count" to servers.size)))
                    ListPage.entries(servers.sortedBy { it.getDisplayName().lowercase() }, page).forEach { server ->
                        val serverName = server.getDisplayName()
                        val state = Formatter.pretty(server.state)
                        val value = "${Formatter.players(messages.format, server.playerCount, server.maxPlayers)}, $state"
                        sender.sendMessage(messages.msg(messages.command.server.list.entry, tags("server" to serverName, "value" to value)))
                    }
                    if (pages > 1) {
                        val command = listOfNotNull("/cloud server list", groupName, "<page>").joinToString(" ")
                        sender.sendMessage(ListPage.footer(messages, messages.command.page, page, pages, command))
                    }
                }
                .permission(Permission.permission(CommandPermissions.SERVER_LIST))
                .build(),
        )
    }

    private fun registerInfo() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("server")
                .literal("info")
                .required("server", stringParser(), CloudSuggestions.servers(api))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val server = findServer(sender, context.get("server")) ?: return@suspendingHandler
                    val messages = configuration.get()
                    val cpuUsage = server.cpuUsage
                    val memoryUsage = server.memoryUsage
                    val heapUsage = server.heapUsage
                    val ip = server.ip
                    sender.sendMessage(messages.msg(messages.command.server.info.title, tags("server" to server.getDisplayName())))
                    listOf<Pair<String, Any?>>(
                        "State" to Formatter.pretty(server.state),
                        "Address" to if (ip == null) messages.format.empty else "$ip:${server.port ?: messages.format.empty}",
                        "Serverhost" to (server.serverhostId ?: messages.format.empty),
                        "Players" to Formatter.players(messages.format, server.playerCount, server.maxPlayers),
                        "Memory" to Formatter.memory(messages.format, server.minMemory, server.maxMemory),
                        "Memory usage" to if (memoryUsage == null) messages.format.empty else Formatter.megabytes(memoryUsage),
                        "Heap usage" to if (heapUsage == null) messages.format.empty else Formatter.megabytes(heapUsage),
                        "CPU usage" to if (cpuUsage == null) messages.format.empty else Formatter.percent(cpuUsage),
                        "Uptime" to Formatter.since(messages.format, server.createdAt()),
                        "Last activity" to Formatter.date(messages.format, server.lastActivity()),
                        "Blueprint" to (server.blueprint?.name ?: messages.format.empty),
                    ).forEach { (key, value) ->
                        sender.sendMessage(messages.msg(messages.command.server.info.entry, tags("key" to key, "value" to value)))
                    }
                }
                .permission(Permission.permission(CommandPermissions.SERVER_INFO))
                .build(),
        )
    }

    private fun registerStart() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("server")
                .literal("start")
                .required("group", stringParser(), CloudSuggestions.groups(api))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val groupName = context.get<String>("group")
                    val messages = configuration.get()
                    val group = findGroup(sender, groupName) ?: return@suspendingHandler
                    if (group.isActive() == false) {
                        sender.sendMessage(messages.msg(messages.command.group.error.disabled, tags("group" to group.name)))
                        return@suspendingHandler
                    }
                    api.group().requestServerStart(group).await()
                    sender.sendMessage(messages.msg(messages.command.server.start.requested, tags("group" to group.name)))
                }
                .permission(Permission.permission(CommandPermissions.SERVER_START))
                .build(),
        )
    }

    private fun registerStop() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("server")
                .literal("stop")
                .required("server", stringParser(), CloudSuggestions.servers(api))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val messages = configuration.get()
                    val server = findServer(sender, context.get("server")) ?: return@suspendingHandler
                    val serverTags = tags("server" to server.getDisplayName())
                    if (!server.isRunning()) {
                        sender.sendMessage(messages.msg(messages.command.server.error.alreadyStopping, serverTags))
                        return@suspendingHandler
                    }
                    api.server().stopServer(server.serverId).await()
                    val restarts = server.persistentServer?.isActive() == true
                    val message = if (restarts) messages.command.server.stop.restarting else messages.command.server.stop.success
                    sender.sendMessage(messages.msg(message, serverTags))
                }
                .permission(Permission.permission(CommandPermissions.SERVER_STOP))
                .build(),
        )
    }

    private fun registerCommand() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("server")
                .literal("command")
                .required("server", stringParser(), CloudSuggestions.servers(api))
                .required("command", stringParser(StringMode.GREEDY))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val command = context.get<String>("command").trim().removePrefix("/")
                    val messages = configuration.get()
                    val server = findServer(sender, context.get("server")) ?: return@suspendingHandler
                    if (!server.isRunning()) {
                        sender.sendMessage(messages.msg(messages.command.server.error.notRunning, tags("server" to server.getDisplayName())))
                        return@suspendingHandler
                    }
                    val tags = tags("server" to server.getDisplayName(), "command" to command)
                    if (command.isBlank()) {
                        sender.sendMessage(messages.msg(messages.command.server.error.commandEmpty, tags))
                        return@suspendingHandler
                    }
                    api.server().sendCommand(server.serverId, command).await()
                    sender.sendMessage(messages.msg(messages.command.server.command.success, tags))
                }
                .permission(Permission.permission(CommandPermissions.SERVER_COMMAND))
                .build(),
        )
    }

    private fun registerWorkflow() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("server")
                .literal("workflow")
                .required("server", stringParser(), CloudSuggestions.servers(api))
                .required("workflow", stringParser(StringMode.GREEDY), CloudSuggestions.serverWorkflows(api))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val workflow = context.get<String>("workflow")
                    val messages = configuration.get()
                    val server = findServer(sender, context.get("server")) ?: return@suspendingHandler
                    if (!server.isRunning()) {
                        sender.sendMessage(messages.msg(messages.command.server.error.notRunning, tags("server" to server.getDisplayName())))
                        return@suspendingHandler
                    }
                    val result = api.server().executeWorkflow(server.serverId, workflow).await()
                    val workflowTags = tags(
                        "server" to server.getDisplayName(),
                        "workflow" to workflow,
                        "reason" to (result.errorMessage() ?: "an unknown error occurred"),
                    )
                    val message = if (result.success()) messages.command.server.workflow.success else messages.command.server.workflow.failed
                    sender.sendMessage(messages.msg(message, workflowTags))
                }
                .permission(Permission.permission(CommandPermissions.SERVER_WORKFLOW))
                .build(),
        )
    }

    private suspend fun isPageArgument(argument: String?): Boolean {
        if (argument == null || argument.toIntOrNull() == null) return false
        return ApiUtils.findGroup(api, argument) == null
    }

    private suspend fun findGroup(sender: C, groupName: String): Group? {
        val group = ApiUtils.findGroup(api, groupName)
        if (group == null) {
            val messages = configuration.get()
            sender.sendMessage(messages.msg(messages.command.group.error.notFound, tags("group" to groupName)))
        }
        return group
    }

    private suspend fun findServer(sender: C, serverName: String): Server? {
        val server = ApiUtils.findServer(api, serverName)
        if (server == null) {
            val messages = configuration.get()
            sender.sendMessage(messages.msg(messages.command.server.error.notFound, tags("server" to serverName)))
        }
        return server
    }
}
