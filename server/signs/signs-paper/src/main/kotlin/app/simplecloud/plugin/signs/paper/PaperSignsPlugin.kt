package app.simplecloud.plugin.signs.paper

import app.simplecloud.api.CloudApi
import app.simplecloud.plugin.core.paper.command.PaperCloudCommandManager
import app.simplecloud.plugin.core.paper.command.PaperCloudSender
import app.simplecloud.plugin.signs.paper.listener.SignListener
import app.simplecloud.plugin.signs.shared.SignManager
import org.bukkit.plugin.java.JavaPlugin
import org.incendo.cloud.paper.PaperCommandManager

class PaperSignsPlugin(
    private val api: CloudApi,
    private val signs: SignManager,
    private val commandManager: PaperCommandManager.Bootstrapped<PaperCloudSender>,
) : JavaPlugin() {

    override fun onEnable() {
        commandManager.onEnable()
        signs.start()
        server.scheduler.runTaskTimer(this, Runnable { signs.tick() }, 1L, 1L)

        server.messenger.registerOutgoingPluginChannel(this, SignListener.CHANNEL)
        server.pluginManager.registerEvents(SignListener(this, signs), this)
    }

    override fun onDisable() {
        PaperCloudCommandManager.unregister(this, commandManager)
        signs.stop()
        api.close()
    }
}
