package app.simplecloud.npc.core.cloud

import app.simplecloud.npc.core.text.NpcPalette

object TargetSumPlaceholders {
    private val TAG = Regex("<\\[([^\\[\\]<>]+)]_([a-z0-9_-]+(?::[^<>]*)?)>", RegexOption.IGNORE_CASE)

    suspend fun resolve(text: String, lists: CloudLists = CloudListCache): String {
        if ("<[" !in text) return text
        val tags = TAG.findAll(text).map { it.value }.distinct().toList()
        val sums = tags.associateWith { tag -> sum(tag, lists) }

        return TAG.replace(text) { match -> sums[match.value] ?: match.value }
    }

    private suspend fun sum(tag: String, lists: CloudLists): String? {
        val (names, placeholder) = TAG.matchEntire(tag)?.destructured ?: return null
        val bridges = names.split(',')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .mapNotNull { ServerBridgeResolver.resolve(it, lists) }
        val values = bridges.map { bridge ->
            NpcPalette.miniMessage.serialize(BridgePlaceholders.append(bridge, "<target_$placeholder>")).trim()
        }
        val numbers = values.mapNotNull(String::toLongOrNull)
        if (numbers.size != values.size) return null

        return numbers.sum().toString()
    }
}
