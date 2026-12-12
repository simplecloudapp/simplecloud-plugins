package app.simplecloud.plugin.proxy.shared.network

import app.simplecloud.api.group.Group
import app.simplecloud.api.persistentserver.PersistentServer
import app.simplecloud.api.server.Server

data class NetworkState(
    val servers: Map<String, Server> = emptyMap(),
    val groups: Map<String, Group> = emptyMap(),
    val persistentServers: Map<String, PersistentServer> = emptyMap(),
    val loaded: Boolean = false,
)
