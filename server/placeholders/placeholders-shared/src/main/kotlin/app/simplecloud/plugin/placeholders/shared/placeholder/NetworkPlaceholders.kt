package app.simplecloud.plugin.placeholders.shared.placeholder

import app.simplecloud.api.CloudApi
import app.simplecloud.api.group.GroupServerType
import app.simplecloud.api.server.Server
import app.simplecloud.api.server.ServerQuery
import app.simplecloud.api.server.ServerState
import kotlinx.coroutines.future.await

object NetworkPlaceholders : PlaceholderType<NetworkPlaceholders.Data> {

    data class Data(val onlinePlayers: Int, val onlineServers: Int)

    override val prefix = "network"

    override val properties = setOf("online_players", "online_servers")

    override fun getValue(resource: Data, property: String): Any? = when (property) {
        "online_players" -> resource.onlinePlayers
        "online_servers" -> resource.onlineServers
        else -> null
    }

    override suspend fun loadCurrent(api: CloudApi): Data? {
        val query = ServerQuery.create().filterByState(ServerState.AVAILABLE, ServerState.INGAME)
        val servers = api.server().getAllServers(query).await()
        val proxies = servers.filter { server -> isProxy(server) }
        if (proxies.isEmpty()) return Data(api.player().onlinePlayerCount.await(), servers.size)
        return Data(proxies.sumOf { proxy -> proxy.playerCount ?: 0 }, servers.size)
    }

    private fun isProxy(server: Server): Boolean = try {
        server.serverBase.type == GroupServerType.PROXY
    } catch (_: IllegalStateException) {
        false
    }

    override suspend fun load(api: CloudApi, target: String): Data? = null
}
