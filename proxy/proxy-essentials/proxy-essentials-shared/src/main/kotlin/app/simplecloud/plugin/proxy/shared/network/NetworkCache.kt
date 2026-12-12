package app.simplecloud.plugin.proxy.shared.network

import app.simplecloud.api.CloudApi
import app.simplecloud.api.event.Subscription
import app.simplecloud.api.group.Group
import app.simplecloud.api.persistentserver.PersistentServer
import app.simplecloud.api.server.Server
import app.simplecloud.api.server.ServerState
import kotlinx.coroutines.*
import kotlinx.coroutines.future.await
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration.Companion.seconds

class NetworkCache(
    private val api: CloudApi,
    private val scope: CoroutineScope,
) {

    private val logger = LoggerFactory.getLogger(NetworkCache::class.java)
    private val state = AtomicReference(NetworkState())
    private val changedDuringReload: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val subscriptions: MutableList<Subscription> = mutableListOf()

    fun isLoaded(): Boolean = state.get().loaded

    fun getServers(): Collection<Server> = state.get().servers.values

    fun getServer(serverId: String): Server? = state.get().servers[serverId]

    fun getServersOfGroup(groupName: String): List<Server> = getServers().filter { it.group?.name == groupName }

    fun findGroup(name: String): Group? = state.get().groups.values.find { it.name == name }

    fun findPersistentServer(name: String): PersistentServer? = state.get().persistentServers.values.find { it.name == name }

    fun start() {
        subscribeServers()
        subscribeGroups()
        subscribePersistentServers()

        scope.launch {
            while (isActive) {
                try {
                    reload()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error("Could not load the servers and groups of the network, keeping the last known state", e)
                }
                delay(if (isLoaded()) 30.seconds else 5.seconds)
            }
        }
    }

    fun stop() {
        subscriptions.forEach { subscription -> subscription.close() }
        subscriptions.clear()
    }

    private suspend fun reload() {
        changedDuringReload.clear()
        val loadedGroups = api.group().allGroups.await().associateBy { it.serverGroupId }
        val loadedPersistentServers = api.persistentServer().allPersistentServers.await().associateBy { it.persistentServerId }
        val loadedServers = api.server().allServers.await()
            .filter { it.state != ServerState.STOPPED }
            .associateBy { it.serverId }

        state.updateAndGet { current ->
            NetworkState(
                servers = merge(current.servers, loadedServers),
                groups = merge(current.groups, loadedGroups),
                persistentServers = merge(current.persistentServers, loadedPersistentServers),
                loaded = true,
            )
        }
    }

    private fun <T> merge(current: Map<String, T>, loaded: Map<String, T>): Map<String, T> =
        loaded.filterKeys { id -> id !in changedDuringReload } + current.filterKeys { id -> id in changedDuringReload }

    private fun subscribeServers() {
        subscriptions.add(
            api.event().server().onStarted { event -> putServer(event.server) },
        )
        subscriptions.add(
            api.event().server().onUpdated { event -> putServer(event.server) },
        )
        subscriptions.add(
            api.event().server().onStateChanged { event ->
                if (event.newState == ServerState.STOPPED) {
                    removeServer(event.serverId)
                } else {
                    putServer(event.server)
                }
            },
        )
        subscriptions.add(api.event().server().onStopped { event -> removeServer(event.serverId) })
        subscriptions.add(api.event().server().onDeleted { event -> removeServer(event.serverId) })
    }

    private fun subscribeGroups() {
        subscriptions.add(api.event().group().onCreated { event -> putGroup(event.group) })
        subscriptions.add(api.event().group().onUpdated { event -> putGroup(event.group) })
        subscriptions.add(
            api.event().group().onDeleted { event ->
                changedDuringReload.add(event.serverGroupId)
                state.updateAndGet { current -> current.copy(groups = current.groups - event.serverGroupId) }
            },
        )
    }

    private fun subscribePersistentServers() {
        subscriptions.add(
            api.event().persistentServer().onCreated { event ->
                refreshPersistentServer(event.persistentServerId, event.persistentServer)
            },
        )
        subscriptions.add(
            api.event().persistentServer().onUpdated { event ->
                refreshPersistentServer(event.persistentServerId, event.persistentServer)
            },
        )
        subscriptions.add(
            api.event().persistentServer().onDeleted { event ->
                changedDuringReload.add(event.persistentServerId)
                state.updateAndGet { current ->
                    current.copy(persistentServers = current.persistentServers - event.persistentServerId)
                }
            },
        )
    }

    private fun putGroup(group: Group) {
        changedDuringReload.add(group.serverGroupId)
        state.updateAndGet { current -> current.copy(groups = current.groups + (group.serverGroupId to group)) }
    }

    private fun refreshPersistentServer(persistentServerId: String, persistentServer: PersistentServer?) {
        changedDuringReload.add(persistentServerId)
        if (persistentServer != null) {
            state.updateAndGet { current ->
                current.copy(persistentServers = current.persistentServers + (persistentServerId to persistentServer))
            }
            return
        }

        scope.launch {
            try {
                val loaded = api.persistentServer().getPersistentServerById(persistentServerId).await()
                state.updateAndGet { current ->
                    current.copy(persistentServers = current.persistentServers + (persistentServerId to loaded))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error("Could not load the persistent server '$persistentServerId'", e)
            }
        }
    }

    private fun putServer(server: Server) {
        changedDuringReload.add(server.serverId)
        if (server.state == ServerState.STOPPED) return
        state.updateAndGet { current -> current.copy(servers = current.servers + (server.serverId to server)) }
    }

    private fun removeServer(serverId: String) {
        changedDuringReload.add(serverId)
        state.updateAndGet { current -> current.copy(servers = current.servers - serverId) }
    }
}
