package app.simplecloud.plugin.proxy.shared

import app.simplecloud.api.CloudApi
import app.simplecloud.api.CloudApiOptions
import app.simplecloud.api.runtime.SimpleCloudRuntime
import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.config.ConfigWatcher
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.core.shared.config.DefaultConfigInstaller
import app.simplecloud.plugin.proxy.shared.command.ProxyCommandHandler
import app.simplecloud.plugin.proxy.shared.command.commands.JoinStateCommand
import app.simplecloud.plugin.proxy.shared.command.commands.LayoutCommand
import app.simplecloud.plugin.proxy.shared.config.LayoutConfig
import app.simplecloud.plugin.proxy.shared.config.MessageConfig
import app.simplecloud.plugin.proxy.shared.config.ProxyEssentialsConfig
import app.simplecloud.plugin.proxy.shared.config.migration.LegacyDirectoryMigrator
import app.simplecloud.plugin.proxy.shared.joinstate.JoinGate
import app.simplecloud.plugin.proxy.shared.joinstate.JoinResult
import app.simplecloud.plugin.proxy.shared.joinstate.JoinStateService
import app.simplecloud.plugin.proxy.shared.layout.LayoutRepository
import app.simplecloud.plugin.proxy.shared.layout.LayoutService
import app.simplecloud.plugin.proxy.shared.layout.ServerIconCache
import app.simplecloud.plugin.proxy.shared.network.NetworkCache
import app.simplecloud.plugin.proxy.shared.platform.ProxyPlatform
import app.simplecloud.plugin.proxy.shared.platform.ProxyPlayer
import app.simplecloud.plugin.proxy.shared.player.PlayerCountService
import app.simplecloud.plugin.proxy.shared.tablist.TabListService
import app.simplecloud.plugin.proxy.shared.utilities.text.MessageFormatter
import kotlinx.coroutines.*
import net.kyori.adventure.text.Component
import org.incendo.cloud.CommandManager
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.seconds

class ProxyEssentials(
    platform: ProxyPlatform,
) {

    private val logger = LoggerFactory.getLogger(ProxyEssentials::class.java)
    private val dir = platform.getDataDirectory()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val api = CloudApi.create(CloudApiOptions.builder().component("proxy-essentials").build())

    private val config = ConfigurationFactory(dir.resolve("config.yml").toFile(), ProxyEssentialsConfig::class.java)
    private val messages = ConfigurationFactory(dir.resolve("messages.yml").toFile(), MessageConfig::class.java)

    private val networkCache = NetworkCache(api, scope)
    private val joinStateService = JoinStateService(api, networkCache, config, scope)
    private val layoutRepository = LayoutRepository(dir.resolve("layout"))
    private val layoutService = LayoutService(api, layoutRepository, joinStateService, config)
    private val playerCountService = PlayerCountService(api, networkCache, platform, config, scope)
    private val joinGate = JoinGate(networkCache, joinStateService, config, messages)
    private val messageFormatter = MessageFormatter(messages, playerCountService, layoutService)
    private val tabListService = TabListService(platform, config, messageFormatter, scope)
    private val serverIconCache = ServerIconCache(dir.resolve("layout").resolve("server-icons"))

    fun <C : CloudSender> start(manager: CommandManager<C>) {
        LegacyDirectoryMigrator.migrate(dir)
        DefaultConfigInstaller.installAll(dir, DEFAULT_RESOURCES, javaClass.classLoader, "config")
        reload()
        ConfigWatcher(dir) { reload() }.start(scope)
        tabListService.start()
        registerCommands(manager)

        if (SimpleCloudRuntime.findServerId().isEmpty) return
        networkCache.start()
        playerCountService.start()
        startJoinStateService()
        startLayoutService()
    }

    fun stop() {
        networkCache.stop()
        joinStateService.stop()
        layoutService.stop()
        scope.cancel()
        api.close()
    }

    private fun reload() {
        config.loadOrCreate(ProxyEssentialsConfig())
        messages.loadOrCreate(MessageConfig())
        layoutRepository.loadLayouts()
    }

    fun checkProxyJoin(player: ProxyPlayer): JoinResult = joinGate.checkProxyJoin(player)

    fun checkServerSwitch(player: ProxyPlayer, serverName: String): JoinResult =
        joinGate.checkServerSwitch(player, serverName)

    fun updateTabList(player: ProxyPlayer) {
        tabListService.update(player)
    }

    fun formatForPlayer(text: String, serverName: String, ping: Long): Component =
        messageFormatter.formatForPlayer(text, serverName, ping)

    fun formatLegacy(text: String): String = messageFormatter.formatLegacy(text)

    fun getLayoutName(domain: String?): String = layoutService.getLayoutName(domain)

    fun getLayout(name: String): LayoutConfig = layoutService.getLayout(name)

    fun getMotd(layoutName: String, layout: LayoutConfig): Component? {
        if (!layout.motd.enabled) return null
        val entry = layoutService.getMotdEntry(layoutName, layout) ?: return null
        return messageFormatter.formatMotd(entry.line1, entry.line2)
    }

    fun getServerIcon(layout: LayoutConfig): String? {
        if (!layout.serverIcon.enabled) return null
        return serverIconCache.get(layout.serverIcon.file)
    }

    fun getOnlinePlayers(): Int = playerCountService.getOnlinePlayers()

    fun getMaxPlayers(): Int = playerCountService.getMaxPlayers()

    private fun <C : CloudSender> registerCommands(manager: CommandManager<C>) {
        ProxyCommandHandler(messages, messageFormatter, manager).register()
        JoinStateCommand(api, config, messages, joinStateService, messageFormatter, manager).register()
        LayoutCommand(
            api,
            config,
            messages,
            joinStateService,
            layoutService,
            layoutRepository,
            messageFormatter,
            manager,
        ).register()
    }

    private fun startJoinStateService() {
        scope.launch {
            while (isActive) {
                try {
                    joinStateService.start()
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error(
                        "Failed to load the join state of this server from the controller, using the initial join state and retrying in 5 seconds",
                        e,
                    )
                }
                delay(5.seconds)
            }
        }
    }

    private fun startLayoutService() {
        scope.launch {
            while (isActive) {
                try {
                    layoutService.start()
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error(
                        "Failed to load the layout of this server from the controller, using the initial layout and retrying in 5 seconds",
                        e,
                    )
                }
                delay(5.seconds)
            }
        }
    }

    private companion object {
        val DEFAULT_RESOURCES = listOf(
            "config.yml",
            "messages.yml",
            "layout/public.yml",
            "layout/maintenance.yml",
            "layout/server-icons/simplecloud.png",
            "layout/server-icons/simplecloud-gray.png",
        )
    }
}
