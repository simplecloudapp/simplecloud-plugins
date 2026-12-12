package app.simplecloud.plugin.prefixes.paper

import app.simplecloud.plugin.core.paper.command.PaperCloudCommandManager
import app.simplecloud.plugin.core.paper.command.PaperCloudSender
import app.simplecloud.plugin.prefixes.api.PrefixesApi
import app.simplecloud.plugin.prefixes.paper.display.PaperDisplayManager
import app.simplecloud.plugin.prefixes.paper.display.PaperTablist
import app.simplecloud.plugin.prefixes.paper.listener.PlayerListener
import app.simplecloud.plugin.prefixes.paper.platform.PaperPlatformImpl
import app.simplecloud.plugin.prefixes.paper.platform.PaperPrefixesListener
import app.simplecloud.plugin.prefixes.shared.Prefixes
import app.simplecloud.plugin.prefixes.shared.command.PrefixesCommand
import org.bukkit.Bukkit
import org.bukkit.plugin.ServicePriority
import org.bukkit.plugin.java.JavaPlugin
import org.incendo.cloud.paper.PaperCommandManager
import space.chunks.customname.paper.CustomNameManagerImpl
import java.util.concurrent.TimeUnit

class PrefixesPaper(
    private val commandManager: PaperCommandManager.Bootstrapped<PaperCloudSender>,
    private val command: PrefixesCommand<PaperCloudSender>,
) : JavaPlugin() {

    private var prefixes: Prefixes? = null

    fun requirePrefixes(): Prefixes {
        check(isEnabled) { "Prefixes is not enabled" }
        return checkNotNull(prefixes) { "Prefixes is not enabled" }
    }

    override fun onEnable() {
        val customNameManager = CustomNameManagerImpl(this)
        customNameManager.registerListeners()

        val prefixes = Prefixes(PaperPlatformImpl(this))
        this.prefixes = prefixes

        prefixes.startup()

        Bukkit.getServicesManager().register(PrefixesApi::class.java, prefixes.api, this, ServicePriority.Normal)

        val manager = PaperDisplayManager(this, prefixes, customNameManager)
        val tablist = PaperTablist()
        Bukkit.getPluginManager().registerEvents(PlayerListener(prefixes, manager, tablist), this)

        val listener = PaperPrefixesListener(this, prefixes, manager, tablist)
        prefixes.sync?.start(tablist, listener)
        Bukkit.getAsyncScheduler().runAtFixedRate(this, { manager.refreshVanished() }, 1L, 1L, TimeUnit.SECONDS)

        prefixes.addListener(listener)

        commandManager.onEnable()
        command.registerExceptionHandler()
        prefixes.api.refreshAll()
    }

    override fun onDisable() {
        PaperCloudCommandManager.unregister(this, commandManager)
        prefixes?.shutdown()
    }
}
