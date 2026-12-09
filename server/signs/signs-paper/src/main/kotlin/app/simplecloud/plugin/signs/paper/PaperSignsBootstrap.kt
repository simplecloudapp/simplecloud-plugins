package app.simplecloud.plugin.signs.paper

import app.simplecloud.api.CloudApi
import app.simplecloud.api.CloudApiOptions
import app.simplecloud.plugin.core.paper.command.PaperCloudCommandManager
import app.simplecloud.plugin.core.paper.command.PaperCloudSender
import app.simplecloud.plugin.core.shared.config.ConfigurationFactory
import app.simplecloud.plugin.signs.shared.SignManager
import app.simplecloud.plugin.signs.shared.command.SignCommand
import app.simplecloud.plugin.signs.shared.config.MessageConfig
import io.papermc.paper.plugin.bootstrap.BootstrapContext
import io.papermc.paper.plugin.bootstrap.PluginBootstrap
import io.papermc.paper.plugin.bootstrap.PluginProviderContext
import org.bukkit.plugin.java.JavaPlugin
import org.incendo.cloud.paper.PaperCommandManager

class PaperSignsBootstrap : PluginBootstrap {

    private lateinit var api: CloudApi
    private lateinit var signs: SignManager
    private lateinit var commandManager: PaperCommandManager.Bootstrapped<PaperCloudSender>

    override fun bootstrap(context: BootstrapContext) {
        SignManager.installDefaults(context.dataDirectory)
        val messages = ConfigurationFactory.create(context.dataDirectory, "messages.yml", MessageConfig())
        api = CloudApi.create(CloudApiOptions.builder().component("signs").disableCache().build())
        signs = SignManager(api, context.dataDirectory, PaperSignRenderer(), messages)
        commandManager = PaperCloudCommandManager.create(context)
        SignCommand(commandManager, signs, messages, PaperSignTargetFinder()).register()
    }

    override fun createPlugin(context: PluginProviderContext): JavaPlugin = PaperSignsPlugin(api, signs, commandManager)
}
