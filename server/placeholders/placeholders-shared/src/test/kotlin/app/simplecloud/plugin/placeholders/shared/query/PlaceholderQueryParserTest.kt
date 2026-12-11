package app.simplecloud.plugin.placeholders.shared.query

import app.simplecloud.plugin.placeholders.shared.PlaceholdersPlugin
import app.simplecloud.plugin.placeholders.shared.placeholder.GroupPlaceholders
import app.simplecloud.plugin.placeholders.shared.placeholder.PersistentServerPlaceholders
import app.simplecloud.plugin.placeholders.shared.placeholder.PlayerPlaceholders
import app.simplecloud.plugin.placeholders.shared.placeholder.ServerPlaceholders
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaceholderQueryParserTest {

    private val parser = PlaceholderQueryParser(PlaceholdersPlugin.TYPES)

    @Test
    fun `placeholders without a target use the current resource`() {
        assertEquals(PlaceholderQuery(ServerPlaceholders, null, "player_count"), parser.parse("server_player_count"))
    }

    @Test
    fun `the target is everything between the prefix and the property`() {
        assertEquals(PlaceholderQuery(ServerPlaceholders, "lobby:1", "name"), parser.parse("server_lobby:1_name"))
    }

    @Test
    fun `targets and properties may contain underscores`() {
        assertEquals(
            PlaceholderQuery(GroupPlaceholders, "bed_wars", "max_players"),
            parser.parse("group_bed_wars_max_players"),
        )
    }

    @Test
    fun `persistent servers are not parsed as servers`() {
        assertEquals(
            PlaceholderQuery(PersistentServerPlaceholders, "survival", "name"),
            parser.parse("persistent_server_survival_name"),
        )
    }

    @Test
    fun `player properties use the viewer without a target`() {
        assertEquals(PlaceholderQuery(PlayerPlaceholders, null, "property_rank"), parser.parse("player_property_rank"))
    }

    @Test
    fun `player properties can target another player`() {
        assertEquals(
            PlaceholderQuery(PlayerPlaceholders, "Steve", "property_rank"),
            parser.parse("player_Steve_property_rank"),
        )
    }

    @Test
    fun `player properties need a property name`() {
        assertNull(parser.parse("player_property_"))
    }

    @Test
    fun `unknown placeholders are not parsed`() {
        assertNull(parser.parse("unknown_name"))
        assertNull(parser.parse("server_lobby-1_unknown"))
    }
}
