package app.simplecloud.core.shared.command

import app.simplecloud.api.CloudApi
import app.simplecloud.api.group.GroupServerType
import app.simplecloud.api.player.CloudPlayer
import app.simplecloud.api.player.ServerSelectionMode
import app.simplecloud.api.server.ServerState
import app.simplecloud.core.shared.command.CloudSuggestions.TARGET_TYPE_GROUP
import app.simplecloud.core.shared.command.CloudSuggestions.TARGET_TYPE_PERSISTENT_SERVER
import app.simplecloud.core.shared.controller.ApiUtils
import app.simplecloud.core.shared.controller.getDisplayName
import app.simplecloud.core.shared.controller.isStopped
import kotlinx.coroutines.future.*
import org.incendo.cloud.kotlin.coroutines.SuspendingSuggestionProvider
import org.incendo.cloud.suggestion.Suggestion
import org.incendo.cloud.suggestion.SuggestionProvider
import java.util.concurrent.ConcurrentHashMap

/** Commonly used suggestion providers for commands. */
object CloudSuggestions {

    const val TARGET_TYPE_GROUP = "group"
    const val TARGET_TYPE_PERSISTENT_SERVER = "ps"
    const val TARGET_TYPE_SERVER = "server"

    private const val PLAYER_CACHE_MILLIS = 3000L
    private val onlinePlayerCache = ConcurrentHashMap<CloudApi, Pair<Long, List<CloudPlayer>>>()

    /** Suggests the names of all groups. */
    fun <C : Any> groups(api: CloudApi): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { _, _ ->
            try {
                api.group().allGroups.await().map { Suggestion.suggestion(it.name) }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    /** Suggests the names of all groups of the given [type]. */
    fun <C : Any> groups(api: CloudApi, type: GroupServerType): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { _, _ ->
            try {
                api.group()
                    .allGroups
                    .await()
                    .filter { it.type == type }
                    .map { Suggestion.suggestion(it.name) }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    /** Suggests the names of all proxy groups. */
    fun <C : Any> proxyGroups(api: CloudApi): SuggestionProvider<C> =
        groups(api, GroupServerType.PROXY)

    /** Suggests the names of all server groups. */
    fun <C : Any> serverGroups(api: CloudApi): SuggestionProvider<C> =
        groups(api, GroupServerType.SERVER)

    /**
     * Suggests the numerical ids of the servers of the group stored in the argument
     * [groupArgument].
     */
    fun <C : Any> serverIds(api: CloudApi, groupArgument: String = "group"): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { context, _ ->
            try {
                val group = context.get<String>(groupArgument)
                api.server()
                    .getServersByGroup(group)
                    .await()
                    .filter { !it.isStopped() }
                    .sortedBy { it.numericalId }
                    .map { Suggestion.suggestion(it.numericalId.toString()) }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    /** Suggests the names of all running servers. */
    fun <C : Any> servers(api: CloudApi): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { _, _ ->
            try {
                api.server()
                    .allServers
                    .await()
                    .filter { !it.isStopped() }
                    .map { Suggestion.suggestion(it.getDisplayName()) }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    /** Suggests the names of all running servers in one of the given [states]. */
    fun <C : Any> servers(api: CloudApi, vararg states: ServerState): SuggestionProvider<C> {
        val stateSet = states.toSet()
        return SuspendingSuggestionProvider<C> { _, _ ->
            try {
                api.server()
                    .allServers
                    .await()
                    .filter { it.state in stateSet }
                    .map { Suggestion.suggestion(it.getDisplayName()) }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()
    }

    /** Suggests the names of all running servers that players can join. */
    fun <C : Any> availableServers(api: CloudApi): SuggestionProvider<C> =
        servers(api, ServerState.AVAILABLE, ServerState.INGAME)

    /** Suggests the names of all persistent servers. */
    fun <C : Any> persistentServers(api: CloudApi): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { _, _ ->
            try {
                api.persistentServer().allPersistentServers.await().map {
                    Suggestion.suggestion(it.name)
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    fun <C : Any> groupWorkflows(api: CloudApi, groupArgument: String = "group"): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { context, _ ->
            try {
                val group = ApiUtils.findGroup(api, context.get(groupArgument))
                group?.workflows?.manual().orEmpty().map { Suggestion.suggestion(it) }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    fun <C : Any> serverWorkflows(api: CloudApi, serverArgument: String = "server"): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { context, _ ->
            try {
                val server = ApiUtils.findServer(api, context.get(serverArgument))
                server?.serverBase?.workflows?.manual().orEmpty().map { Suggestion.suggestion(it) }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    /** Suggests the names of all online players. */
    fun <C : Any> onlinePlayers(api: CloudApi): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { _, _ ->
            try {
                cachedOnlinePlayers(api).map { Suggestion.suggestion(it.name) }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    /** Suggests the names of all online players except the command sender. */
    fun <C : CloudSender> otherOnlinePlayers(api: CloudApi): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { context, _ ->
            try {
                val uniqueId = context.sender().getUniqueId()
                cachedOnlinePlayers(api)
                    .filter { it.uniqueId != uniqueId }
                    .map { Suggestion.suggestion(it.name) }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    /* Suggests the names of all players connected to the server stored in the argument [arg]. */
    fun <C : Any> playersOnServer(api: CloudApi, arg: String = "server"): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { context, _ ->
            try {
                val server = context.get<String>(arg)
                api.player().getOnlinePlayers(server).await().map {
                    Suggestion.suggestion(it.name)
                }
            } catch (_: Exception) {
                emptyList()
            }
        }.asSuggestionProvider()

    /**
     * Suggests the names of all players connected to the proxy stored in the argument
     * [proxyArgument].
     */
    fun <C : Any> playersOnProxy(
        api: CloudApi,
        proxyArgument: String = "proxy",
    ): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { context, _ ->
            try {
                val proxy = context.get<String>(proxyArgument)
                cachedOnlinePlayers(api)
                    .filter { it.connectedProxyName.equals(proxy, true) }
                    .map { Suggestion.suggestion(it.name) }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    fun <C : Any> playerProperties(api: CloudApi, playerArgument: String = "player"): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { context, _ ->
            try {
                val name = context.get<String>(playerArgument)
                val player = cachedOnlinePlayers(api).firstOrNull { it.name.equals(name, true) }
                    ?: ApiUtils.findPlayer(api, name)
                player?.properties.orEmpty().keys.sorted().map { Suggestion.suggestion(it) }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    private suspend fun cachedOnlinePlayers(api: CloudApi): List<CloudPlayer> {
        val now = System.currentTimeMillis()
        val cached = onlinePlayerCache[api]
        if (cached != null && now - cached.first < PLAYER_CACHE_MILLIS) return cached.second
        val players = api.player().onlinePlayers.await()
        onlinePlayerCache[api] = now to players
        return players
    }

    /** Suggests the target types [TARGET_TYPE_GROUP] and [TARGET_TYPE_PERSISTENT_SERVER]. */
    fun <C : Any> targetTypes(): SuggestionProvider<C> =
        of(TARGET_TYPE_GROUP, TARGET_TYPE_PERSISTENT_SERVER)

    /**
     * Suggests group, persistent server or server names, depending on the target type stored in the
     * argument [targetTypeArgument].
     */
    fun <C : Any> targets(
        api: CloudApi,
        targetTypeArgument: String = "targetType",
    ): SuggestionProvider<C> =
        SuspendingSuggestionProvider<C> { context, _ ->
            try {
                val targetType = context.get<String>(targetTypeArgument)
                when {
                    targetType.equals(TARGET_TYPE_GROUP, true) ->
                        api.group().allGroups.await().map { Suggestion.suggestion(it.name) }

                    targetType.equals(TARGET_TYPE_PERSISTENT_SERVER, true) ->
                        api.persistentServer().allPersistentServers.await().map {
                            Suggestion.suggestion(it.name)
                        }

                    targetType.equals(TARGET_TYPE_SERVER, true) ->
                        api.server()
                            .allServers
                            .await()
                            .filter { !it.isStopped() }
                            .map { Suggestion.suggestion(it.getDisplayName()) }

                    else -> emptyList()
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
            .asSuggestionProvider()

    /** Suggests all known [ServerState]s. */
    fun <C : Any> serverStates(): SuggestionProvider<C> =
        of(
            ServerState.entries
                .filter { it != ServerState.UNKNOWN_STATE }
                .map { it.name.lowercase() },
        )

    fun <C : Any> selectionModes(): SuggestionProvider<C> =
        of(ServerSelectionMode.entries.map { it.name.lowercase() })

    /** Suggests all known [GroupServerType]s. */
    fun <C : Any> serverTypes(): SuggestionProvider<C> =
        of(
            GroupServerType.entries
                .filter { it != GroupServerType.UNKNOWN_SERVER }
                .map { it.name.lowercase() },
        )

    /** Suggests the given fixed [values]. */
    fun <C : Any> of(vararg values: String): SuggestionProvider<C> = of(values.toList())

    /** Suggests the given fixed [values]. */
    fun <C : Any> of(values: Collection<String>): SuggestionProvider<C> {
        val suggestions = values.map { Suggestion.suggestion(it) }
        return SuggestionProvider.blocking { _, _ -> suggestions }
    }
}
