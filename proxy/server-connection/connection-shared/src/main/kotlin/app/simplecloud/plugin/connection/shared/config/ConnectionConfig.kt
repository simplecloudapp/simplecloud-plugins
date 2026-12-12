package app.simplecloud.plugin.connection.shared.config

import app.simplecloud.core.shared.config.VersionedConfig
import app.simplecloud.core.shared.matcher.OperationType
import app.simplecloud.core.shared.matcher.ServerMatcherConfiguration
import app.simplecloud.plugin.connection.shared.utilities.config.ConfigVersion
import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class ConnectionConfig(
    override val version: Int = ConfigVersion.VERSION,
    val registration: RegistrationConfig = RegistrationConfig(),
    val address: AddressConfig = AddressConfig(),
    val connections: List<ConnectionEntry> = emptyList(),
    val networkJoinTargets: NetworkJoinTargetsConfig = NetworkJoinTargetsConfig(),
    val fallback: FallbackConfig = FallbackConfig(),
) : VersionedConfig

@ConfigSerializable
data class RegistrationConfig(
    val enabled: Boolean = true,
    val serverNamePattern: String = "<group>-<numerical_id>",
    val persistentServerNamePattern: String = "<name>",
    val ignoreServerGroupsAndPersistentServers: List<String> = emptyList(),
    val additionalServers: List<RegistrationServer> = emptyList(),
    val syncInterval: Int = 10,
)

@ConfigSerializable
data class RegistrationServer(
    val name: String = "",
    val address: String = "",
    val port: Int = 0,
)

@ConfigSerializable
data class AddressConfig(
    val routes: List<SubdomainRoute> = emptyList(),
)

@ConfigSerializable
data class SubdomainRoute(
    val subdomain: String = "",
    val targetConnection: String = "",
)

@ConfigSerializable
data class ConnectionEntry(
    val name: String = "",
    val serverNameMatcher: ServerMatcherConfiguration = ServerMatcherConfiguration(),
    val rules: List<ConnectionRule> = emptyList(),
)

@ConfigSerializable
data class ConnectionRule(
    val type: RuleType = RuleType.PERMISSION,
    val name: String = "",
    val value: String = "",
    val operation: OperationType = OperationType.EQUALS,
    val negate: Boolean = false,
    val bypassPermission: String = "",
)

enum class RuleType {
    PERMISSION,
    ENV,
}

@ConfigSerializable
data class NetworkJoinTargetsConfig(
    val enabled: Boolean = true,
    val targetConnections: List<TargetConnection> = emptyList(),
)

@ConfigSerializable
data class TargetConnection(
    val name: String = "",
    val priority: Int = 0,
)

@ConfigSerializable
data class FallbackConfig(
    val enabled: Boolean = true,
    val targetConnections: List<FallbackTargetConnection> = emptyList(),
)

@ConfigSerializable
data class FallbackTargetConnection(
    val name: String = "",
    val priority: Int = 0,
    val from: List<String> = emptyList(),
)
