package app.simplecloud.npc.core.cloud

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class TargetSumPlaceholdersTest {

    private val lists = FakeCloudLists(emptyList(), emptyList(), emptyList())

    @Test
    fun `text without target lists stays as it is`() = runBlocking {
        val text = "<brand><target_name> <target_online_players> [a,b]"

        assertEquals(text, TargetSumPlaceholders.resolve(text, lists))
    }

    @Test
    fun `unknown targets count as 0`() = runBlocking {
        assertEquals(
            "Online: 0 / 0",
            TargetSumPlaceholders.resolve("Online: <[Lobby, BedWars]_online_players> / <[Duels]_player_count:all>", lists),
        )
    }
}
