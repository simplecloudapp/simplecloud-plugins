package app.simplecloud.plugin.placeholders.paper.expansion

import app.simplecloud.plugin.placeholders.shared.BuildConstants
import app.simplecloud.plugin.placeholders.shared.placeholder.PlaceholderType
import app.simplecloud.plugin.placeholders.shared.query.PlaceholderQuery
import app.simplecloud.plugin.placeholders.shared.resolve.PlaceholderResolver
import io.github.miniplaceholders.api.Expansion
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue
import org.bukkit.entity.Player
import java.util.UUID

class MiniPlaceholdersExpansion(
    private val resolver: PlaceholderResolver,
    types: List<PlaceholderType<*>>,
) {

    private val expansion = createExpansion(types)

    fun register() = expansion.register()

    fun unregister() {
        if (expansion.registered()) expansion.unregister()
    }

    private fun createExpansion(types: List<PlaceholderType<*>>): Expansion {
        val builder = Expansion.builder("simplecloud").author("SimpleCloud").version(BuildConstants.VERSION)
        types.forEach { type ->
            type.properties.forEach { property ->
                register(builder, type, "${type.prefix}_$property") { arguments -> property to arguments }
            }
            type.propertyPrefixes.forEach { prefix ->
                register(builder, type, "${type.prefix}_${prefix.removeSuffix("_")}") { arguments ->
                    "$prefix${arguments.firstOrNull().orEmpty()}" to arguments.drop(1)
                }
            }
        }
        return builder.build()
    }

    private fun register(
        builder: Expansion.Builder,
        type: PlaceholderType<*>,
        key: String,
        split: (List<String>) -> Pair<String, List<String>>,
    ) {
        if (type.isViewerScoped()) {
            builder.audiencePlaceholder(Player::class.java, key) { player, queue, _ ->
                resolve(type, queue, player.uniqueId, split)
            }
        } else {
            builder.globalPlaceholder(key) { queue, _ -> resolve(type, queue, null, split) }
        }
    }

    private fun resolve(
        type: PlaceholderType<*>,
        queue: ArgumentQueue,
        viewer: UUID?,
        split: (List<String>) -> Pair<String, List<String>>,
    ): Tag {
        val arguments = mutableListOf<String>()
        while (queue.hasNext()) arguments += queue.pop().value()

        val (property, targetArguments) = split(arguments)
        val target = targetArguments.joinToString(":").ifEmpty { null }
        val value = resolver.resolve(PlaceholderQuery(type, target, property), viewer)
        return Tag.selfClosingInserting(Component.text(value))
    }
}
