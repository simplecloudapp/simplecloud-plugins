package app.simplecloud.plugin.command.shared.command.commands

import app.simplecloud.api.CloudApi
import app.simplecloud.api.group.Group
import app.simplecloud.api.player.CloudPlayer
import app.simplecloud.api.player.ConnectOutcome
import app.simplecloud.api.player.ConnectStatus
import app.simplecloud.api.player.PlayerProfile
import app.simplecloud.api.player.PlayerSession
import app.simplecloud.api.player.ServerSelectionMode
import app.simplecloud.api.server.Server
import app.simplecloud.core.shared.adventure.miniMessage
import app.simplecloud.core.shared.adventure.tags
import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.command.CloudSuggestions
import app.simplecloud.core.shared.command.CloudSuggestions.TARGET_TYPE_GROUP
import app.simplecloud.core.shared.command.CloudSuggestions.TARGET_TYPE_PERSISTENT_SERVER
import app.simplecloud.core.shared.command.CloudSuggestions.TARGET_TYPE_SERVER
import app.simplecloud.core.shared.command.ListPage
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.core.shared.controller.ApiUtils
import app.simplecloud.core.shared.controller.getIdentifiers
import app.simplecloud.core.shared.controller.isRunning
import app.simplecloud.plugin.command.shared.config.MessageConfig
import app.simplecloud.plugin.command.shared.utilities.CommandPermissions
import app.simplecloud.plugin.command.shared.utilities.Formatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.future.*
import org.incendo.cloud.CommandManager
import org.incendo.cloud.kotlin.coroutines.extension.suspendingHandler
import org.incendo.cloud.parser.standard.EnumParser.enumParser
import org.incendo.cloud.parser.standard.IntegerParser.integerParser
import org.incendo.cloud.parser.standard.StringParser.StringMode
import org.incendo.cloud.parser.standard.StringParser.stringParser
import org.incendo.cloud.permission.Permission
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

class PlayerCommand<C : CloudSender>(
    private val api: CloudApi,
    private val configuration: ConfigurationFactory<MessageConfig>,
    private val scope: CoroutineScope,
    private val manager: CommandManager<C>,
) {

    private val types = listOf(TARGET_TYPE_GROUP, TARGET_TYPE_PERSISTENT_SERVER, TARGET_TYPE_SERVER)

    fun register() {
        registerList()
        registerInfo()
        registerSessions()
        registerProfiles()
        registerProperties()
        registerPropertySet()
        registerPropertyDelete()
        registerSend()
        registerSendAll()
        registerSendFrom()
        registerMessage()
        registerKick()
    }

    private fun registerList() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("list")
                .optional("targetType", stringParser(), CloudSuggestions.of(types))
                .optional("target", stringParser(), CloudSuggestions.targets(api))
                .optional("page", integerParser(1))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val typeArgument = context.getOrDefault("targetType", null as String?)
                    val pageArgument = typeArgument?.toIntOrNull()
                    val targetType = if (pageArgument == null) typeArgument else null
                    val target = context.getOrDefault("target", null as String?)
                    val requestedPage = pageArgument ?: context.getOrDefault("page", 1)
                    val messages = configuration.get()
                    if ((targetType == null) != (target == null)) {
                        sender.sendMessage(messages.msg(messages.command.exception.syntax, tags("command" to "/cloud player list [<group|ps|server> <target>] [page]")))
                        return@suspendingHandler
                    }
                    val players = if (targetType == null || target == null) {
                        api.player().onlinePlayers.await()
                    } else {
                        val resolvedTarget = findTarget(sender, targetType, target, null) ?: return@suspendingHandler
                        ApiUtils.getPlayersOnTarget(api, resolvedTarget)
                    }
                    if (players.isEmpty()) {
                        sender.sendMessage(messages.msg(messages.command.player.list.empty))
                        return@suspendingHandler
                    }
                    val pages = ListPage.count(players.size)
                    val page = requestedPage.coerceIn(1, pages)
                    sender.sendMessage(messages.msg(messages.command.player.list.title, tags("count" to players.size)))
                    ListPage.entries(players.sortedBy { it.name.lowercase() }, page).forEach { player ->
                        sender.sendMessage(
                            messages.msg(
                                messages.command.player.list.entry,
                                tags(
                                    "playername" to player.name,
                                    "displayname" to player.displayName,
                                    "value" to (player.connectedServerName ?: messages.format.empty),
                                ),
                            ),
                        )
                    }
                    if (pages > 1) {
                        val command = listOfNotNull("/cloud player list", targetType, target, "<page>").joinToString(" ")
                        sender.sendMessage(ListPage.footer(messages, messages.command.page, page, pages, command))
                    }
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_LIST))
                .build(),
        )
    }

    private fun registerInfo() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("info")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val messages = configuration.get()
                    val player = findPlayer(sender, context.get("player")) ?: return@suspendingHandler
                    val session = if (player.isOnline) api.player().findCurrentSession(player.uniqueId).await().orElse(null) else null
                    sender.sendMessage(messages.msg(messages.command.player.info.title, playerTags(player)))
                    val entries = listOf<Pair<String, Any?>>(
                        "Name" to player.name,
                        "UUID" to player.uniqueId,
                        "Display name" to player.displayName,
                        "Online" to Formatter.yesNo(messages.format, player.isOnline),
                        "Online time" to player.onlineTimeSeconds.seconds,
                        "First seen" to Formatter.date(messages.format, player.firstSeen()),
                        "Last seen" to if (player.isOnline) "Now" else Formatter.date(messages.format, player.lastSeen()),
                    )
                    val onlineEntries = if (!player.isOnline) {
                        emptyList()
                    } else {
                        listOf<Pair<String, Any?>>(
                            "Server" to (player.connectedServerName ?: messages.format.empty),
                            "Proxy" to (player.connectedProxyName ?: messages.format.empty),
                            "Session" to if (session == null) messages.format.empty else "${Formatter.since(messages.format, session.loginTime())} since ${Formatter.date(messages.format, session.loginTime())}",
                            "Protocol" to (session?.clientVersion() ?: messages.format.empty),
                            "Online mode" to Formatter.yesNo(messages.format, session?.onlineMode()),
                            "Language" to (session?.clientSettings()?.locale() ?: messages.format.empty),
                        )
                    }
                    (entries + onlineEntries).forEach { (key, value) ->
                        sender.sendMessage(messages.msg(messages.command.player.info.entry, tags("key" to key, "value" to value)))
                    }
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_INFO))
                .build(),
        )
    }

    private fun registerSessions() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("sessions")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .optional("page", integerParser(1))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val messages = configuration.get()
                    val sessionMessages = messages.command.player.sessions
                    val player = findPlayer(sender, context.get("player")) ?: return@suspendingHandler
                    val requestedPage = context.getOrDefault("page", 1)
                    val requestedSessions = loadSessions(player.uniqueId, requestedPage)
                    val page = if (requestedSessions.isEmpty()) 1 else requestedPage
                    val sessions = if (page == requestedPage) requestedSessions else loadSessions(player.uniqueId, page)
                    if (sessions.isEmpty()) {
                        sender.sendMessage(messages.msg(sessionMessages.empty, tags("playername" to player.name)))
                        return@suspendingHandler
                    }
                    sender.sendMessage(messages.msg(sessionMessages.title, playerTags(player)))
                    sessions.take(ListPage.SIZE).forEach { session ->
                        val date = Formatter.date(messages.format, session.loginTime())
                        val value = "${sessionTime(messages, session)}, protocol ${session.clientVersion()}"
                        sender.sendMessage(messages.msg(sessionMessages.entry, tags("date" to date, "value" to value)))
                    }
                    val command = "/cloud player sessions ${player.name} <page>"
                    sendFooter(sender, page, sessions.size > ListPage.SIZE, command)
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_INFO))
                .build(),
        )
    }

    private suspend fun loadSessions(player: UUID, page: Int): List<PlayerSession> =
        api.player().getSessions(player, ListPage.SIZE + 1, (page - 1) * ListPage.SIZE).await()

    private fun sessionTime(messages: MessageConfig, session: PlayerSession): String {
        val duration = session.durationSeconds()
        return when {
            session.isActive -> "online for ${Formatter.since(messages.format, session.loginTime())}"
            duration == null -> messages.format.empty
            else -> duration.seconds.toString()
        }
    }

    private fun registerProfiles() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("profiles")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .optional("page", integerParser(1))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val messages = configuration.get()
                    val profileMessages = messages.command.player.profiles
                    val player = findPlayer(sender, context.get("player")) ?: return@suspendingHandler
                    val requestedPage = context.getOrDefault("page", 1)
                    val requestedProfiles = loadProfiles(player.uniqueId, requestedPage)
                    val page = if (requestedProfiles.isEmpty()) 1 else requestedPage
                    val profiles = if (page == requestedPage) requestedProfiles else loadProfiles(player.uniqueId, page)
                    if (profiles.isEmpty()) {
                        sender.sendMessage(messages.msg(profileMessages.empty, tags("playername" to player.name)))
                        return@suspendingHandler
                    }
                    sender.sendMessage(messages.msg(profileMessages.title, playerTags(player)))
                    profiles.take(ListPage.SIZE).forEach { profile ->
                        val date = Formatter.date(messages.format, profile.createdAt())
                        sender.sendMessage(messages.msg(profileMessages.entry, tags("name" to profile.name(), "date" to date)))
                    }
                    val command = "/cloud player profiles ${player.name} <page>"
                    sendFooter(sender, page, profiles.size > ListPage.SIZE, command)
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_INFO))
                .build(),
        )
    }

    private suspend fun loadProfiles(player: UUID, page: Int): List<PlayerProfile> =
        api.player().getProfiles(player, ListPage.SIZE + 1, (page - 1) * ListPage.SIZE).await()

    private fun sendFooter(sender: C, page: Int, hasNext: Boolean, command: String) {
        if (page == 1 && !hasNext) return
        val pages = if (hasNext) page + 1 else page
        val messages = configuration.get()
        sender.sendMessage(ListPage.footer(messages, messages.command.page, page, pages, command))
    }

    private fun registerProperties() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("properties")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val messages = configuration.get()
                    val propertyMessages = messages.command.player.properties
                    val player = findPlayer(sender, context.get("player")) ?: return@suspendingHandler
                    val properties = player.properties
                    if (properties.isEmpty()) {
                        sender.sendMessage(messages.msg(propertyMessages.empty, tags("playername" to player.name)))
                        return@suspendingHandler
                    }
                    sender.sendMessage(messages.msg(propertyMessages.title, playerTags(player), tags("count" to properties.size)))
                    properties.toSortedMap().forEach { (key, value) ->
                        sender.sendMessage(messages.msg(propertyMessages.entry, tags("key" to key, "value" to value)))
                    }
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_PROPERTIES))
                .build(),
        )
    }

    private fun registerPropertySet() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("properties")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .literal("set")
                .required("key", stringParser(), CloudSuggestions.playerProperties(api))
                .required("value", stringParser(StringMode.GREEDY))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val key = context.get<String>("key")
                    val value = context.get<String>("value")
                    val messages = configuration.get()
                    val player = findPlayer(sender, context.get("player")) ?: return@suspendingHandler
                    api.player().updatePlayerProperty(player.uniqueId, key, value).await()
                    val propertyTags = tags("playername" to player.name, "key" to key, "value" to value)
                    sender.sendMessage(messages.msg(messages.command.player.properties.set, propertyTags))
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_PROPERTIES))
                .build(),
        )
    }

    private fun registerPropertyDelete() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("properties")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .literal("delete")
                .required("key", stringParser(), CloudSuggestions.playerProperties(api))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val key = context.get<String>("key")
                    val messages = configuration.get()
                    val player = findPlayer(sender, context.get("player")) ?: return@suspendingHandler
                    val propertyTags = tags("playername" to player.name, "key" to key)
                    if (key !in player.properties) {
                        sender.sendMessage(messages.msg(messages.command.player.properties.notFound, propertyTags))
                        return@suspendingHandler
                    }
                    api.player().deletePlayerProperty(player.uniqueId, key).await()
                    sender.sendMessage(messages.msg(messages.command.player.properties.deleted, propertyTags))
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_PROPERTIES))
                .build(),
        )
    }

    private fun registerSend() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("send")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .required("targetType", stringParser(), CloudSuggestions.of(types))
                .required("target", stringParser(), CloudSuggestions.targets(api))
                .optional("mode", enumParser(ServerSelectionMode::class.java))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val mode = context.getOrDefault("mode", null as ServerSelectionMode?)
                    val messages = configuration.get()
                    val player = findPlayer(sender, context.get("player")) ?: return@suspendingHandler
                    if (!player.isOnline) {
                        sender.sendMessage(
                            messages.msg(messages.command.player.error.notOnline, tags("playername" to player.name)),
                        )
                        return@suspendingHandler
                    }
                    val target = findTarget(sender, context.get("targetType"), context.get("target"), mode)
                        ?: return@suspendingHandler
                    sendConnectResult(sender, player, ApiUtils.getTargetName(target), ApiUtils.connect(player, target, mode))
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_SEND))
                .build(),
        )
    }

    private fun sendConnectResult(sender: C, player: CloudPlayer, targetName: String, result: ConnectOutcome) {
        val messages = configuration.get()
        val playerTags = tags(
            "playername" to player.name,
            "displayname" to player.displayName,
            "target" to targetName,
        )
        val message = when (result.status()) {
            ConnectStatus.SUCCESS -> messages.msg(messages.command.player.send.success, playerTags)

            ConnectStatus.ALREADY_CONNECTED -> messages.msg(messages.command.player.error.sameTarget, playerTags)

            ConnectStatus.NO_SERVER_AVAILABLE, ConnectStatus.SERVER_NOT_REGISTERED, ConnectStatus.TARGET_NOT_FOUND ->
                messages.msg(messages.command.player.error.targetNotFound, tags("target" to targetName))

            ConnectStatus.PLAYER_NOT_ONLINE ->
                messages.msg(messages.command.player.error.notOnline, tags("playername" to player.name))

            else -> messages.msg(messages.command.player.error.sendFailed, playerTags)
        }
        sender.sendMessage(message)
    }

    private fun registerSendAll() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("sendall")
                .required("targetType", stringParser(), CloudSuggestions.of(types))
                .required("target", stringParser(), CloudSuggestions.targets(api))
                .optional("mode", enumParser(ServerSelectionMode::class.java))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val mode = context.getOrDefault("mode", null as ServerSelectionMode?)
                    val messages = configuration.get()
                    val target = findTarget(sender, context.get("targetType"), context.get("target"), mode)
                        ?: return@suspendingHandler
                    val players = api.player().onlinePlayers.await()
                    if (players.isEmpty()) {
                        sender.sendMessage(messages.msg(messages.command.player.error.noOnlinePlayers))
                        return@suspendingHandler
                    }
                    val results = ApiUtils.connectAll(players, target, mode)
                    sendConnectResults(sender, results, ApiUtils.getTargetName(target), messages.command.player.send.successAll, "")
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_SEND))
                .build(),
        )
    }

    private fun registerSendFrom() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("sendfrom")
                .required("source", stringParser(), CloudSuggestions.servers(api))
                .required("targetType", stringParser(), CloudSuggestions.of(types))
                .required("target", stringParser(), CloudSuggestions.targets(api))
                .optional("mode", enumParser(ServerSelectionMode::class.java))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val mode = context.getOrDefault("mode", null as ServerSelectionMode?)
                    val target = findTarget(sender, context.get("targetType"), context.get("target"), mode)
                        ?: return@suspendingHandler
                    sendFrom(sender, context.get("source"), target, mode)
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_SEND))
                .build(),
        )
    }

    private suspend fun sendFrom(sender: C, source: String, target: Any, mode: ServerSelectionMode?) {
        val messages = configuration.get()
        val sourceKey = source.lowercase()
        val serverSources = api.server().allServers.await()
            .filter { sourceKey in it.getIdentifiers() || (it.group?.name ?: it.serverGroupId).equals(source, true) }
            .map { it.getIdentifiers() }
        val persistentServerSources = api.persistentServer().allPersistentServers.await()
            .map { it.getIdentifiers() }
            .filter { sourceKey in it }
        val sourceIdentifiers = (serverSources + persistentServerSources).flatten().toSet()
        if (sourceIdentifiers.isEmpty()) {
            sender.sendMessage(messages.msg(messages.command.player.error.sourceNotFound, tags("source" to source)))
            return
        }
        val players = ApiUtils.getPlayersOn(api, sourceIdentifiers)
        if (players.isEmpty()) {
            sender.sendMessage(messages.msg(messages.command.player.error.noSourcePlayers, tags("source" to source)))
            return
        }
        val results = ApiUtils.connectAll(players, target, mode)
        sendConnectResults(sender, results, ApiUtils.getTargetName(target), messages.command.player.send.successFromServer, source)
    }

    private fun sendConnectResults(sender: C, results: List<ConnectOutcome?>, targetName: String, success: String, source: String) {
        val messages = configuration.get()
        val sent = results.count { it?.status() == ConnectStatus.SUCCESS }
        val message = when {
            sent > 0 -> messages.msg(success, tags("count" to sent, "source" to source, "target" to targetName))

            results.all { it?.status() == ConnectStatus.ALREADY_CONNECTED } ->
                messages.msg(messages.command.player.error.allOnTarget, tags("target" to targetName))

            else -> messages.msg(messages.command.player.error.sendAllFailed, tags("target" to targetName))
        }
        sender.sendMessage(message)
    }

    private fun registerMessage() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("message")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .required("message", stringParser(StringMode.GREEDY))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val playerName = context.get<String>("player")
                    val message = context.get<String>("message")
                    val messages = configuration.get()
                    if (message.isBlank()) {
                        sender.sendMessage(
                            messages.msg(messages.command.player.error.messageEmpty, tags("playername" to playerName)),
                        )
                        return@suspendingHandler
                    }
                    val player = ApiUtils.findPlayer(api, playerName)
                    if (player == null || !player.isOnline) {
                        sender.sendMessage(
                            messages.msg(messages.command.player.error.notOnline, tags("playername" to playerName)),
                        )
                        return@suspendingHandler
                    }
                    player.sendMessage(miniMessage.deserialize(message))
                    sender.sendMessage(
                        messages.msg(
                            messages.command.player.message.success,
                            tags("playername" to player.name, "displayname" to player.displayName),
                        ),
                    )
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_MESSAGE))
                .build(),
        )
    }

    private fun registerKick() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("kick")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .optional("reason", stringParser(StringMode.GREEDY))
                .suspendingHandler(scope) { context ->
                    val sender = context.sender()
                    val playerName = context.get<String>("player")
                    val reason = context.getOrDefault("reason", null as String?)
                    val messages = configuration.get()
                    val player = ApiUtils.findPlayer(api, playerName)
                    if (player == null || !player.isOnline) {
                        sender.sendMessage(messages.msg(messages.command.player.error.notOnline, tags("playername" to playerName)))
                        return@suspendingHandler
                    }
                    val kickMessage = if (reason.isNullOrBlank()) null else miniMessage.deserialize(reason)
                    if (!api.player().kick(player.uniqueId, kickMessage).await()) {
                        sender.sendMessage(messages.msg(messages.command.player.error.notOnline, tags("playername" to player.name)))
                        return@suspendingHandler
                    }
                    sender.sendMessage(
                        messages.msg(
                            messages.command.player.kick.success,
                            tags("playername" to player.name, "displayname" to player.displayName),
                        ),
                    )
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_KICK))
                .build(),
        )
    }

    private suspend fun findPlayer(sender: C, name: String): CloudPlayer? {
        val player = ApiUtils.findPlayer(api, name)
        if (player == null) {
            val messages = configuration.get()
            sender.sendMessage(messages.msg(messages.command.player.error.notFound, tags("playername" to name)))
        }
        return player
    }

    private fun playerTags(player: CloudPlayer) =
        tags("playername" to player.name, "displayname" to player.displayName)

    private suspend fun findTarget(sender: C, targetType: String, target: String, mode: ServerSelectionMode?): Any? {
        val messages = configuration.get()
        if (types.none { it.equals(targetType, true) }) {
            sender.sendMessage(messages.msg(messages.command.usage.invalidTargetType))
            return null
        }
        val resolvedTarget = ApiUtils.findTarget(api, targetType, target)
        return when {
            resolvedTarget == null -> {
                sender.sendMessage(messages.msg(messages.command.player.error.targetNotFound, tags("target" to target)))
                null
            }

            resolvedTarget is Server && !resolvedTarget.isRunning() -> {
                sender.sendMessage(messages.msg(messages.command.player.error.targetNotFound, tags("target" to target)))
                null
            }

            mode != null && resolvedTarget !is Group -> {
                sender.sendMessage(messages.msg(messages.command.usage.modeOnlyForGroups))
                null
            }

            else -> resolvedTarget
        }
    }
}
