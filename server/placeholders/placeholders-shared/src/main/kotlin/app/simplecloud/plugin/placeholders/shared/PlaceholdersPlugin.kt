package app.simplecloud.plugin.placeholders.shared

import app.simplecloud.api.CloudApi
import app.simplecloud.api.CloudApiOptions
import app.simplecloud.plugin.placeholders.shared.placeholder.GroupPlaceholders
import app.simplecloud.plugin.placeholders.shared.placeholder.NetworkPlaceholders
import app.simplecloud.plugin.placeholders.shared.placeholder.PersistentServerPlaceholders
import app.simplecloud.plugin.placeholders.shared.placeholder.PlaceholderType
import app.simplecloud.plugin.placeholders.shared.placeholder.PlayerPlaceholders
import app.simplecloud.plugin.placeholders.shared.placeholder.ServerPlaceholders
import app.simplecloud.plugin.placeholders.shared.query.PlaceholderQuery
import app.simplecloud.plugin.placeholders.shared.resolve.PlaceholderResolver
import java.util.UUID

class PlaceholdersPlugin {

    private val api = CloudApi.create(CloudApiOptions.builder().component("placeholders").build())
    private val resolver = PlaceholderResolver(api, TYPES)

    fun start() {
        resolver.start()
    }

    fun shutdown() {
        resolver.shutdown()
        api.close()
    }

    fun resolve(params: String, viewer: UUID?): String? = resolver.resolve(params, viewer)

    fun resolve(query: PlaceholderQuery, viewer: UUID?): String = resolver.resolve(query, viewer)

    companion object {
        val TYPES: List<PlaceholderType<*>> = listOf(
            PersistentServerPlaceholders,
            ServerPlaceholders,
            GroupPlaceholders,
            NetworkPlaceholders,
            PlayerPlaceholders,
        )
    }
}
