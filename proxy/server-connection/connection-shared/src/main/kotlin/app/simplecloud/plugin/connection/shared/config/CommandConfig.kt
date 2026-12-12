package app.simplecloud.plugin.connection.shared.config

import app.simplecloud.core.shared.config.VersionedConfig
import app.simplecloud.plugin.connection.shared.utilities.config.ConfigVersion
import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class CommandConfig(
    override val version: Int = ConfigVersion.VERSION,
    val commands: List<CommandEntry> = emptyList(),
) : VersionedConfig

@ConfigSerializable
data class CommandEntry(
    val name: String = "",
    val aliases: List<String> = emptyList(),
    val permission: String = "",
    val messages: CommandMessages = CommandMessages(),
    val targetConnections: List<FallbackTargetConnection> = emptyList(),
)

@ConfigSerializable
data class CommandMessages(
    val alreadyConnected: String = "<prefix> <warning>You are already on this server.",
    val noTargetConnectionFound: String = "<prefix> <error>There is no server to send you to right now.",
)
