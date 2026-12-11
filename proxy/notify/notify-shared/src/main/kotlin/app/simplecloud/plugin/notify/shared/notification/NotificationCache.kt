package app.simplecloud.plugin.notify.shared.notification

import app.simplecloud.api.player.PlayerApi
import app.simplecloud.core.shared.command.CloudSender
import kotlinx.coroutines.*
import kotlinx.coroutines.future.*
import org.slf4j.LoggerFactory
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class NotificationCache(
    private val api: PlayerApi,
    private val scope: CoroutineScope,
) {

    private val logger = LoggerFactory.getLogger(NotificationCache::class.java)
    private val disabledTypes: MutableMap<UUID, Set<NotificationType>> = ConcurrentHashMap()
    private val requested: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
    private val online: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    fun load(sender: CloudSender) {
        val id = sender.getUniqueId() ?: return
        online.add(id)
        if (NotificationType.entries.none { type -> type.canReceive(sender) }) return
        load(id)
    }

    fun unload(id: UUID) {
        online.remove(id)
        requested.remove(id)
        disabledTypes.remove(id)
    }

    fun isEnabled(id: UUID, type: NotificationType): Boolean {
        val disabled = disabledTypes[id]
        if (disabled == null) {
            load(id)
            return true
        }
        return type !in disabled
    }

    fun update(id: UUID, properties: Map<String, String>) {
        disabledTypes.computeIfPresent(id) { _, _ -> disabledTypesOf(properties) }
    }

    suspend fun fetchDisabledTypes(id: UUID): Set<NotificationType> =
        disabledTypesOf(api.find(id).await().map { player -> player.properties }.orElse(emptyMap()))

    suspend fun setEnabled(id: UUID, types: Collection<NotificationType>, value: Boolean) {
        api.updatePlayerProperties(id, types.associate { type -> propertyOf(type) to value.toString() }).await()
        disabledTypes.computeIfPresent(id) { _, disabled -> if (value) disabled - types.toSet() else disabled + types }
    }

    fun clear() {
        online.clear()
        requested.clear()
        disabledTypes.clear()
    }

    private fun load(id: UUID) {
        if (id !in online || !requested.add(id)) return
        scope.launch {
            try {
                disabledTypes[id] = fetchDisabledTypes(id)
                if (id !in requested) disabledTypes.remove(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                requested.remove(id)
                logger.error("Failed to load the notify settings of '$id'", e)
            }
        }
    }

    private fun disabledTypesOf(properties: Map<String, String>): Set<NotificationType> = NotificationType.entries
        .filter { type -> properties[propertyOf(type)]?.toBooleanStrictOrNull() == false }
        .toSet()

    private fun propertyOf(type: NotificationType): String = "notify.${type.key}.enabled"
}
