package app.simplecloud.plugin.placeholders.shared.resolve

import app.simplecloud.api.testing.TestCloud
import app.simplecloud.plugin.placeholders.shared.PlaceholdersPlugin
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaceholderResolverTest {

    private val cloud = TestCloud.create()
    private val resolver = PlaceholderResolver(cloud.api(), PlaceholdersPlugin.TYPES)

    @BeforeTest
    fun start() {
        resolver.start()
    }

    @AfterTest
    fun close() {
        resolver.shutdown()
        cloud.close()
    }

    @Test
    fun `servers are resolved by group and numerical id`() {
        cloud.createGroup("lobby").startServer()

        assertEquals("lobby-1", awaitResolved("server_lobby:1_name"))
    }

    @Test
    fun `group player counts include the players on its servers`() {
        val lobby = cloud.createGroup("lobby").startServer()
        cloud.createPlayer("Steve").login().join(lobby)

        assertEquals("1", awaitResolved("group_lobby_player_count"))
    }

    @Test
    fun `missing targets resolve to an empty value`() {
        assertEquals("", awaitResolved("group_missing_name"))
    }

    @Test
    fun `player placeholders use the viewer`() {
        val steve = cloud.createPlayer("Steve")

        assertEquals("Steve", awaitResolved("player_name", steve.uniqueId))
    }

    @Test
    fun `player placeholders without a viewer are empty`() {
        assertEquals("", resolver.resolve("player_name"))
    }

    @Test
    fun `player properties refresh when they change`() {
        val steve = cloud.createPlayer("Steve")
        steve.setProperty("rank", "vip")
        assertEquals("vip", awaitResolved("player_property_rank", steve.uniqueId))

        steve.setProperty("rank", "mvp")

        cloud.awaitUntil { resolver.resolve("player_property_rank", steve.uniqueId) == "mvp" }
    }

    @Test
    fun `unknown placeholders are not resolved`() {
        assertNull(resolver.resolve("unknown_name"))
    }

    private fun awaitResolved(params: String, viewer: UUID? = null): String? {
        cloud.awaitUntil { resolver.resolve(params, viewer) != "..." }
        return resolver.resolve(params, viewer)
    }
}
