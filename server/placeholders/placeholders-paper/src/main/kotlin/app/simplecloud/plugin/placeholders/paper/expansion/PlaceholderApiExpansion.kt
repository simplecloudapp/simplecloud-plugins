package app.simplecloud.plugin.placeholders.paper.expansion

import app.simplecloud.plugin.placeholders.shared.BuildConstants
import app.simplecloud.plugin.placeholders.shared.PlaceholdersPlugin
import me.clip.placeholderapi.expansion.PlaceholderExpansion
import org.bukkit.OfflinePlayer

class PlaceholderApiExpansion(
    private val placeholders: PlaceholdersPlugin,
) : PlaceholderExpansion() {

    override fun getIdentifier() = "simplecloud"

    override fun getAuthor() = "SimpleCloud"

    override fun getVersion() = BuildConstants.VERSION

    override fun persist() = true

    override fun onRequest(player: OfflinePlayer?, params: String): String? = placeholders.resolve(params, player?.uniqueId)
}
