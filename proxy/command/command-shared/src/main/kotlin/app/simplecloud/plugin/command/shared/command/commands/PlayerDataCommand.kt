package app.simplecloud.plugin.command.shared.command.commands

import app.simplecloud.api.CloudApi
import app.simplecloud.api.player.CloudPlayer
import app.simplecloud.api.player.PlayerSession
import app.simplecloud.core.shared.adventure.tags
import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.command.CloudSuggestions
import app.simplecloud.core.shared.command.ListPage
import app.simplecloud.core.shared.controller.ApiUtils
import app.simplecloud.plugin.command.shared.CommandPlugin
import app.simplecloud.plugin.command.shared.utilities.CommandPermissions
import kotlinx.coroutines.future.*
import org.incendo.cloud.CommandManager
import org.incendo.cloud.kotlin.coroutines.extension.suspendingHandler
import org.incendo.cloud.parser.standard.IntegerParser.integerParser
import org.incendo.cloud.parser.standard.StringParser.StringMode
import org.incendo.cloud.parser.standard.StringParser.stringParser
import org.incendo.cloud.permission.Permission
import kotlin.time.Duration.Companion.seconds

class PlayerDataCommand<C : CloudSender>(
    private val api: CloudApi,
    private val plugin: CommandPlugin,
    private val manager: CommandManager<C>,
) {

    private val formatter get() = plugin.formatter

    fun register() {
        registerSessions()
        registerProfiles()
        registerProperties()
        registerPropertySet()
        registerPropertyDelete()
    }

    private fun registerSessions() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("sessions")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .optional("page", integerParser(1))
                .suspendingHandler(plugin.scope) { context ->
                    val sender = context.sender()
                    val messages = plugin.config
                    val sessionMessages = messages.command.player.sessions
                    val player = findPlayer(sender, context.get("player")) ?: return@suspendingHandler
                    val (page, sessions) = loadPage(context.getOrDefault("page", 1)) { offset ->
                        api.player().getSessions(player.uniqueId, ListPage.SIZE + 1, offset).await()
                    }
                    if (sessions.isEmpty()) {
                        sender.sendMessage(messages.msg(sessionMessages.empty, tags("playername" to player.name)))
                        return@suspendingHandler
                    }
                    sender.sendMessage(messages.msg(sessionMessages.title, playerTags(player)))
                    sessions.take(ListPage.SIZE).forEach { session ->
                        val entryTags = tags("date" to formatter.date(session.loginTime()), "value" to sessionText(session))
                        sender.sendMessage(messages.msg(sessionMessages.entry, entryTags))
                    }
                    val command = "/cloud player sessions ${player.name} <page>"
                    sendFooter(sender, page, sessions.size > ListPage.SIZE, command)
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_INFO))
                .build(),
        )
    }

    private fun sessionText(session: PlayerSession): String {
        val duration = session.durationSeconds()
        val time = when {
            session.isActive -> "online for ${formatter.since(session.loginTime())}"
            duration == null -> formatter.empty
            else -> duration.seconds.toString()
        }
        return "$time, protocol ${session.clientVersion()}"
    }

    private fun registerProfiles() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("profiles")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .optional("page", integerParser(1))
                .suspendingHandler(plugin.scope) { context ->
                    val sender = context.sender()
                    val messages = plugin.config
                    val profileMessages = messages.command.player.profiles
                    val player = findPlayer(sender, context.get("player")) ?: return@suspendingHandler
                    val (page, profiles) = loadPage(context.getOrDefault("page", 1)) { offset ->
                        api.player().getProfiles(player.uniqueId, ListPage.SIZE + 1, offset).await()
                    }
                    if (profiles.isEmpty()) {
                        sender.sendMessage(messages.msg(profileMessages.empty, tags("playername" to player.name)))
                        return@suspendingHandler
                    }
                    sender.sendMessage(messages.msg(profileMessages.title, playerTags(player)))
                    profiles.take(ListPage.SIZE).forEach { profile ->
                        val entryTags = tags("name" to profile.name(), "date" to formatter.date(profile.createdAt()))
                        sender.sendMessage(messages.msg(profileMessages.entry, entryTags))
                    }
                    val command = "/cloud player profiles ${player.name} <page>"
                    sendFooter(sender, page, profiles.size > ListPage.SIZE, command)
                }
                .permission(Permission.permission(CommandPermissions.PLAYER_INFO))
                .build(),
        )
    }

    private fun registerProperties() {
        manager.command(
            manager.commandBuilder("cloud", "sc", "simplecloud")
                .literal("player")
                .literal("properties")
                .required("player", stringParser(), CloudSuggestions.onlinePlayers(api))
                .suspendingHandler(plugin.scope) { context ->
                    val sender = context.sender()
                    val messages = plugin.config
                    val propertyMessages = messages.command.player.properties
                    val player = findPlayer(sender, context.get("player")) ?: return@suspendingHandler
                    val properties = player.properties
                    if (properties.isEmpty()) {
                        sender.sendMessage(messages.msg(propertyMessages.empty, tags("playername" to player.name)))
                        return@suspendingHandler
                    }
                    val titleTags = tags("count" to properties.size)
                    sender.sendMessage(messages.msg(propertyMessages.title, playerTags(player), titleTags))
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
                .suspendingHandler(plugin.scope) { context ->
                    val sender = context.sender()
                    val key = context.get<String>("key")
                    val value = context.get<String>("value")
                    val messages = plugin.config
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
                .suspendingHandler(plugin.scope) { context ->
                    val sender = context.sender()
                    val key = context.get<String>("key")
                    val messages = plugin.config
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

    private suspend fun findPlayer(sender: C, name: String): CloudPlayer? {
        val player = ApiUtils.findPlayer(api, name)
        if (player == null) {
            val messages = plugin.config
            sender.sendMessage(messages.msg(messages.command.player.error.notFound, tags("playername" to name)))
        }
        return player
    }

    private suspend fun <T> loadPage(page: Int, load: suspend (Int) -> List<T>): Pair<Int, List<T>> {
        val entries = load((page - 1) * ListPage.SIZE)
        if (entries.isNotEmpty() || page == 1) return page to entries
        return 1 to load(0)
    }

    private fun sendFooter(sender: C, page: Int, hasNext: Boolean, command: String) {
        if (page == 1 && !hasNext) return
        val pages = if (hasNext) page + 1 else page
        val messages = plugin.config
        sender.sendMessage(ListPage.footer(messages, messages.command.page, page, pages, command))
    }

    private fun playerTags(player: CloudPlayer) =
        tags("playername" to player.name, "displayname" to player.displayName)
}
