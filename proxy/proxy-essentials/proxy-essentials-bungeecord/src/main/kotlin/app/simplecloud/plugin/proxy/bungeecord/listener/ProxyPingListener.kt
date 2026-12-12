package app.simplecloud.plugin.proxy.bungeecord.listener

import app.simplecloud.core.bungeecord.text.BungeeComponentConverter
import app.simplecloud.plugin.proxy.shared.ProxyEssentials
import app.simplecloud.plugin.proxy.shared.utilities.LocalPingSourceMatcher
import net.md_5.bungee.api.Favicon
import net.md_5.bungee.api.ServerPing
import net.md_5.bungee.api.event.ProxyPingEvent
import net.md_5.bungee.api.plugin.Listener
import net.md_5.bungee.event.EventHandler
import java.io.ByteArrayInputStream
import java.net.InetSocketAddress
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO

class ProxyPingListener(
    private val essentials: ProxyEssentials,
) : Listener {

    private val favicons = ConcurrentHashMap<String, Favicon>()

    @EventHandler
    fun onProxyPing(event: ProxyPingEvent) {
        val layoutName = essentials.getLayoutName(event.connection.virtualHost?.hostString)
        val layout = essentials.getLayout(layoutName)
        val response = event.response

        val motd = essentials.getMotd(layoutName, layout)
        if (motd != null) {
            response.descriptionComponent = BungeeComponentConverter.toBungee(motd)
        }

        val icon = essentials.getServerIcon(layout)
        val favicon = if (icon != null) toFavicon(icon) else null
        if (favicon != null) {
            response.setFavicon(favicon)
        }

        if (layout.version.name.enabled) {
            response.version =
                ServerPing.Protocol(essentials.formatLegacy(layout.version.name.text), -1)
        }

        val address = event.connection.socketAddress as? InetSocketAddress
        if (!LocalPingSourceMatcher.isLocal(address?.address)) {
            val onlinePlayers = essentials.getOnlinePlayers()
            val countedMaxPlayers = essentials.getMaxPlayers()
            val maxPlayersOverride = layout.version.slots.resolveMaxPlayersOverride(onlinePlayers, countedMaxPlayers)
            val maxPlayers = maxPlayersOverride ?: response.players.max
            val samplePlayers = if (layout.playerList.enabled && layout.playerList.playerList.isNotEmpty()) {
                layout.playerList.playerList.map { ServerPing.PlayerInfo(essentials.formatLegacy(it), UUID.randomUUID()) }.toTypedArray()
            } else {
                response.players.sample
            }
            response.players = ServerPing.Players(maxPlayers, onlinePlayers, samplePlayers)
        }
    }

    private fun toFavicon(icon: String): Favicon? {
        val cached = favicons[icon]
        if (cached != null) return cached

        val bytes = Base64.getDecoder().decode(icon.substringAfter(","))
        val image = ImageIO.read(ByteArrayInputStream(bytes)) ?: return null
        val favicon = Favicon.create(image)
        favicons[icon] = favicon
        return favicon
    }
}
