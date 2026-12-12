package app.simplecloud.plugin.prefixes.minestom

import app.simplecloud.core.minestom.permission.MinestomPermissions
import app.simplecloud.plugin.prefixes.api.PrefixesApi
import app.simplecloud.plugin.prefixes.api.PrefixesApiProvider
import app.simplecloud.plugin.prefixes.minestom.display.MinestomDisplayManager
import app.simplecloud.plugin.prefixes.minestom.display.MinestomTablist
import app.simplecloud.plugin.prefixes.minestom.listener.PlayerListener
import app.simplecloud.plugin.prefixes.minestom.platform.MinestomPlatformImpl
import app.simplecloud.plugin.prefixes.minestom.platform.MinestomPrefixesListener
import app.simplecloud.plugin.prefixes.shared.Prefixes
import app.simplecloud.plugin.prefixes.shared.PrefixesConstants
import net.luckperms.api.LuckPerms
import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player
import net.minestom.server.event.EventNode
import space.chunks.customname.minestom.CustomNamesMinestom
import java.nio.file.Path
import java.util.function.BiPredicate

class PrefixesMinestom private constructor(
    directory: Path,
    permission: BiPredicate<Player, String>?,
    luckPerms: LuckPerms?,
) {

    private val node = EventNode.all("simplecloud-prefixes").setPriority(Int.MAX_VALUE)
    private val permissions = MinestomPermissions(permission)
    private val platform = MinestomPlatformImpl(directory, permissions, luckPerms)
    private val prefixes = Prefixes(platform)
    private val manager = MinestomDisplayManager(prefixes, CustomNamesMinestom.getManager())
    private val tablist = MinestomTablist()
    private val listener = MinestomPrefixesListener(prefixes, manager, tablist)
    private val logger = PrefixesConstants.LOGGER

    fun shutdown() {
        MinecraftServer.getGlobalEventHandler().removeChild(node)
        prefixes.shutdown()
        CustomNamesMinestom.shutdown()
    }

    private fun init() {
        CustomNamesMinestom.init()
        prefixes.startup()
        prefixes.addListener(listener)

        PlayerListener(prefixes, manager, tablist).register(node)
        MinecraftServer.getGlobalEventHandler().addChild(node)

        if (prefixes.config.get().general.source.equals(PrefixesConstants.CONFIG_SOURCE, ignoreCase = true) && !permissions.hasCheck) {
            logger.warn("Source Type is set to '${PrefixesConstants.CONFIG_SOURCE}', but no permission check was registered!")
        }

        prefixes.sync?.start(tablist, listener)
        prefixes.api.refreshAll()
    }

    companion object {
        @JvmStatic
        fun getApi(): PrefixesApi = PrefixesApiProvider.get()

        @JvmStatic
        fun builder(directory: Path): PrefixesMinestomBuilder = PrefixesMinestomBuilder(directory)

        internal fun start(
            directory: Path,
            permission: BiPredicate<Player, String>?,
            luckPerms: LuckPerms?,
        ): PrefixesMinestom {
            val instance = PrefixesMinestom(directory, permission, luckPerms)
            instance.init()
            return instance
        }
    }
}
