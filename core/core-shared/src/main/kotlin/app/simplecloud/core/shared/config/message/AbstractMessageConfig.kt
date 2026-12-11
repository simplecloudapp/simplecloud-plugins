package app.simplecloud.core.shared.config.message

import app.simplecloud.core.shared.adventure.miniMessage
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver

abstract class AbstractMessageConfig(
    palette: Map<String, String>,
    variables: Map<String, String>,
) {

    val tags: TagResolver = createTags(palette, variables)

    fun msg(
        message: String,
        vararg extra: TagResolver,
    ): Component = miniMessage.deserialize(message, TagResolver.resolver(*extra, tags))

    private fun createTags(palette: Map<String, String>, variables: Map<String, String>): TagResolver {
        val colors = MessagePalette.resolver(palette)
        val environment = TagResolver.resolver("env") { arguments, _ ->
            val name = arguments.popOr("env name expected").value()
            val default = if (arguments.hasNext()) arguments.pop().value() else ""
            Tag.preProcessParsed(System.getenv(name) ?: default)
        }
        val variableTags = variables.map { (key, value) ->
            TagResolver.resolver(key, Tag.selfClosingInserting(miniMessage.deserialize(value, colors, environment)))
        }
        return TagResolver.resolver(colors, environment, TagResolver.resolver(variableTags))
    }
}
