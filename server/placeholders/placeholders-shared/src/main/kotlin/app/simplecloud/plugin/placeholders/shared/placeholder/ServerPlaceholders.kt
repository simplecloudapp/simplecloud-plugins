package app.simplecloud.plugin.placeholders.shared.placeholder

import app.simplecloud.api.CloudApi
import app.simplecloud.api.server.Server
import kotlinx.coroutines.future.await
import java.time.Duration
import java.time.Instant
import java.util.Locale

object ServerPlaceholders : PlaceholderType<Server> {

    private const val ID_PREFIX = "id:"

    override val prefix = "server"

    override val properties = setOf(
        "id",
        "name",
        "group",
        "type",
        "host",
        "numerical_id",
        "ip",
        "port",
        "max_players",
        "min_memory",
        "max_memory",
        "player_count",
        "state",
        "cpu_usage",
        "memory_usage",
        "heap_usage",
        "uptime",
        "uptime_seconds",
    )

    override fun getValue(resource: Server, property: String): Any? = when (property) {
        "id" -> resource.serverId
        "name" -> serverName(resource)
        "group" -> resource.serverBase.name
        "type" -> resource.serverBase.type
        "host" -> resource.serverhostId
        "numerical_id" -> resource.numericalId
        "ip" -> resource.ip
        "port" -> resource.port
        "max_players" -> resource.maxPlayers
        "min_memory" -> resource.minMemory
        "max_memory" -> resource.maxMemory
        "player_count" -> resource.playerCount
        "state" -> resource.state
        "cpu_usage" -> format("%.1f", resource.cpuUsage)
        "memory_usage" -> format("%.0f", resource.memoryUsage)
        "heap_usage" -> format("%.0f", resource.heapUsage)
        "uptime" -> PlayerPlaceholders.formatDuration(uptimeSeconds(resource))
        "uptime_seconds" -> uptimeSeconds(resource)
        else -> null
    }

    private fun format(pattern: String, value: Double?): String? = if (value == null) null else pattern.format(Locale.getDefault(), value)

    private fun uptimeSeconds(server: Server): Long =
        Duration.between(server.createdAt(), Instant.now()).toSeconds().coerceAtLeast(0)

    override suspend fun loadCurrent(api: CloudApi): Server? = api.server().currentServer.await()

    private fun serverName(server: Server): String {
        val group = server.group
        if (group != null) return "${group.name}-${server.numericalId}"
        return server.persistentServer?.name ?: server.serverId
    }

    override suspend fun load(api: CloudApi, target: String): Server? = when {
        target.startsWith(ID_PREFIX) -> loadById(api, target.removePrefix(ID_PREFIX))
        target.contains(':') -> loadByNumericalId(api, target)
        else -> api.server().findServerByName(target).await().orElse(null)
    }

    private suspend fun loadById(api: CloudApi, serverId: String): Server? {
        if (serverId.isBlank()) return null
        return api.server().findServerById(serverId).await().orElse(null)
    }

    private suspend fun loadByNumericalId(api: CloudApi, target: String): Server? {
        val separator = target.lastIndexOf(':')
        if (separator <= 0) return null

        val groupName = target.substring(0, separator)
        val numericalId = target.substring(separator + 1).toIntOrNull() ?: return null
        return api.server().findServerByNumericalId(groupName, numericalId).await().orElse(null)
    }
}
