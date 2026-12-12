package app.simplecloud.plugin.placeholders.paper.expansion

import app.simplecloud.plugin.placeholders.shared.BuildConstants
import app.simplecloud.plugin.placeholders.shared.PlaceholdersPlugin
import app.simplecloud.plugin.placeholders.shared.placeholder.PlaceholderType
import app.simplecloud.plugin.placeholders.shared.query.PlaceholderQuery
import io.github.miniplaceholders.api.Expansion
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue
import org.bukkit.entity.Player
import java.util.UUID

class MiniPlaceholdersExpansion(
    private val placeholders: PlaceholdersPlugin,
) {

    private val expansion = createExpansion()

    fun register() = expansion.register()

    fun unregister() {
        if (expansion.registered()) expansion.unregister()
    }

    private fun createExpansion(): Expansion {
        val builder = Expansion.builder("simplecloud").author("SimpleCloud").version(BuildConstants.VERSION)
        PlaceholdersPlugin.TYPES.forEach { type ->
            type.properties.forEach { property -> register(builder, type, property) }
            type.propertyPrefixes.forEach { prefix -> register(builder, type, prefix) }
        }
        return builder.build()
    }

    private fun register(builder: Expansion.Builder, type: PlaceholderType<*>, property: String) {
        val key = "${type.prefix}_${property.removeSuffix("_")}"
        if (type.isViewerScoped()) {
            builder.audiencePlaceholder(Player::class.java, key) { player, queue, _ ->
                resolve(type, property, queue, player.uniqueId)
            }
        } else {
            builder.globalPlaceholder(key) { queue, _ -> resolve(type, property, queue, null) }
        }
    }

    private fun resolve(type: PlaceholderType<*>, property: String, queue: ArgumentQueue, viewer: UUID?): Tag {
        val arguments = mutableListOf<String>()
        while (queue.hasNext()) arguments += queue.pop().value()

        val value = placeholders.resolve(query(type, property, arguments), viewer)
        return Tag.selfClosingInserting(Component.text(value))
    }

    private fun query(type: PlaceholderType<*>, property: String, arguments: List<String>): PlaceholderQuery {
        if (property !in type.propertyPrefixes) return PlaceholderQuery(type, target(arguments), property)
        return PlaceholderQuery(type, target(arguments.drop(1)), property + arguments.firstOrNull().orEmpty())
    }

    private fun target(arguments: List<String>): String? = arguments.joinToString(":").ifEmpty { null }
}
