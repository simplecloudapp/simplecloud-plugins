package app.simplecloud.plugin.prefixes.paper.display

import app.simplecloud.plugin.prefixes.shared.utilities.PriorityFormatter
import io.papermc.paper.adventure.PaperAdventure
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.minecraft.world.scores.PlayerTeam
import net.minecraft.world.scores.Scoreboard
import net.minecraft.world.scores.TeamColor
import java.util.Optional

class PaperPlayerTeam(
    name: String,
    priority: Int,
    prefix: Component = Component.empty(),
    suffix: Component = Component.empty(),
    color: TextColor = NamedTextColor.WHITE,
    hideNameTag: Boolean,
) : PlayerTeam(Scoreboard(), "${PriorityFormatter.format(priority)}_$name") {

    init {
        players.add(name)
        nameTagVisibility = if (hideNameTag) Visibility.NEVER else Visibility.ALWAYS
        this.color = Optional.of(TeamColor.valueOf(NamedTextColor.nearestTo(color).toString().uppercase()))

        setPlayerPrefix(PaperAdventure.asVanilla(prefix))
        setPlayerSuffix(PaperAdventure.asVanilla(suffix))
    }

    fun hasSameDisplay(other: PaperPlayerTeam): Boolean = displayValues() == other.displayValues()

    private fun displayValues(): List<Any?> =
        listOf(name, players.toSet(), nameTagVisibility, color, playerPrefix, playerSuffix)
}
