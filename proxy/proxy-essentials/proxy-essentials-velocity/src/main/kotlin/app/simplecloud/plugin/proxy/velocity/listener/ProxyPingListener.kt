package app.simplecloud.plugin.proxy.velocity.listener

import app.simplecloud.plugin.proxy.shared.ProxyEssentials
import app.simplecloud.plugin.proxy.shared.utilities.LocalPingSourceMatcher
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyPingEvent
import com.velocitypowered.api.proxy.server.ServerPing
import com.velocitypowered.api.util.Favicon
import java.util.UUID
import kotlin.jvm.optionals.getOrNull

class ProxyPingListener(
    private val essentials: ProxyEssentials,
) {

    @Subscribe
    fun onProxyPing(event: ProxyPingEvent) {
        val layoutName = essentials.getLayoutName(event.connection.virtualHost.getOrNull()?.hostString)
        val layout = essentials.getLayout(layoutName)
        val builder = event.ping.asBuilder()

        val motd = essentials.getMotd(layoutName, layout)
        if (motd != null) {
            builder.description(motd)
        }

        val icon = essentials.getServerIcon(layout)
        if (icon != null) {
            builder.favicon(Favicon(icon))
        }

        if (layout.version.name.enabled) {
            builder.version(ServerPing.Version(-1, essentials.formatLegacy(layout.version.name.text)))
        }

        if (!LocalPingSourceMatcher.isLocal(event.connection.remoteAddress.address)) {
            val onlinePlayers = essentials.getOnlinePlayers()
            val countedMaxPlayers = essentials.getMaxPlayers()
            val maxPlayersOverride = layout.version.slots.resolveMaxPlayersOverride(onlinePlayers, countedMaxPlayers)
            builder.onlinePlayers(onlinePlayers)
            if (maxPlayersOverride != null) {
                builder.maximumPlayers(maxPlayersOverride)
            }

            if (layout.playerList.enabled && layout.playerList.playerList.isNotEmpty()) {
                builder.clearSamplePlayers()
                builder.samplePlayers(
                    *layout.playerList.playerList.map {
                        ServerPing.SamplePlayer(essentials.formatLegacy(it), UUID.randomUUID())
                    }.toTypedArray(),
                )
            }
        }

        event.ping = builder.build()
    }
}
