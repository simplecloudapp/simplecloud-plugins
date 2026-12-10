package app.simplecloud.plugin.placeholders.shared.resolve

import app.simplecloud.api.CloudApi
import app.simplecloud.api.event.Subscription
import app.simplecloud.api.player.CloudPlayer
import app.simplecloud.plugin.placeholders.shared.placeholder.PlaceholderType
import app.simplecloud.plugin.placeholders.shared.query.PlaceholderQuery
import app.simplecloud.plugin.placeholders.shared.query.PlaceholderQueryParser
import com.github.benmanes.caffeine.cache.AsyncCacheLoader
import com.github.benmanes.caffeine.cache.AsyncLoadingCache
import com.github.benmanes.caffeine.cache.Caffeine
import kotlinx.coroutines.*
import kotlinx.coroutines.future.future
import org.slf4j.LoggerFactory
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

class PlaceholderResolver(
    private val api: CloudApi,
    private val parser: PlaceholderQueryParser = PlaceholderQueryParser(),
    private val loadingValue: String = "...",
) {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val logger = LoggerFactory.getLogger(PlaceholderResolver::class.java)

    private val cache = createCache(5.seconds)

    private val playerCache = createCache(60.seconds)

    private val subscriptions: MutableList<Subscription> = mutableListOf()

    fun start() {
        val events = api.event().player()
        subscriptions.add(events.onLogin { event -> refreshPlayer(event.playerId) })
        subscriptions.add(events.onDisconnect { event -> refreshPlayer(event.playerId) })
        subscriptions.add(events.onServerSwitch { event -> refreshPlayer(event.playerId) })
        subscriptions.add(events.onProfileChanged { event -> refreshPlayer(event.playerId) })
        subscriptions.add(events.onPropertiesUpdated { event -> refreshPlayer(event.playerId) })
    }

    fun resolve(params: String, viewer: UUID? = null): String? {
        val query = parser.parse(params) ?: return null
        return resolve(query, viewer)
    }

    fun resolve(query: PlaceholderQuery, viewer: UUID? = null): String {
        val target = query.target ?: viewerTarget(query.type, viewer)
        if (target == null && query.type.isViewerScoped()) return ""

        val future = cacheOf(query.type).get(ResourceKey(query.type, target))
        if (!future.isDone) return loadingValue

        val resource = future.exceptionally { null }.getNow(null)?.resource ?: return ""

        @Suppress("UNCHECKED_CAST")
        val type = query.type as PlaceholderType<Any>
        return type.getValue(resource, query.property)?.toString().orEmpty()
    }

    @Suppress("IgnoredReturnValue")
    fun preloadCurrent(types: List<PlaceholderType<*>>) {
        types.filterNot { it.isViewerScoped() }.forEach { cache.get(ResourceKey(it, null)) }
    }

    private fun viewerTarget(type: PlaceholderType<*>, viewer: UUID?): String? {
        if (!type.isViewerScoped() || viewer == null) return null
        return viewer.toString()
    }

    fun shutdown() {
        subscriptions.forEach { subscription -> subscription.close() }
        subscriptions.clear()
        scope.cancel()
    }

    private fun createCache(refresh: Duration): AsyncLoadingCache<ResourceKey, CachedResource> = Caffeine.newBuilder()
        .maximumSize(1_000L)
        .refreshAfterWrite(refresh.toJavaDuration())
        .expireAfterAccess(5.minutes.toJavaDuration())
        .buildAsync(AsyncCacheLoader { key, _ -> scope.future { CachedResource(load(key)) } })

    private fun cacheOf(type: PlaceholderType<*>): AsyncLoadingCache<ResourceKey, CachedResource> =
        if (type.isViewerScoped()) playerCache else cache

    private fun refreshPlayer(id: UUID) {
        playerCache.asMap().forEach { (key, future) ->
            val player = future.exceptionally { null }.getNow(null)?.resource as? CloudPlayer
            if (key.target == id.toString() || player?.uniqueId == id) playerCache.synchronous().refresh(key)
        }
    }

    private suspend fun load(key: ResourceKey): Any? = try {
        if (key.target == null) key.type.loadCurrent(api) else key.type.load(api, key.target)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.warn("Failed to load {} placeholder for target {}", key.type.prefix, key.target ?: "<current>", e)
        null
    }

    private data class ResourceKey(val type: PlaceholderType<*>, val target: String?)

    private class CachedResource(val resource: Any?)
}
