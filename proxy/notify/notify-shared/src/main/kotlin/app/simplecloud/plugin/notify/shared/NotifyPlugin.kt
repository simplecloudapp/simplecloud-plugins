package app.simplecloud.plugin.notify.shared

import app.simplecloud.api.CloudApi
import app.simplecloud.api.CloudApiOptions
import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.config.ConfigWatcher
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.plugin.notify.shared.command.NotifyCommand
import app.simplecloud.plugin.notify.shared.config.MessageConfig
import app.simplecloud.plugin.notify.shared.listener.NotificationListener
import app.simplecloud.plugin.notify.shared.notification.NotificationCache
import app.simplecloud.plugin.notify.shared.platform.NotifyPlatform
import kotlinx.coroutines.*
import org.incendo.cloud.CommandManager
import java.util.UUID

class NotifyPlugin(private val platform: NotifyPlatform) {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val api = CloudApi.create(CloudApiOptions.builder().component("notify").build())
    private val configuration = ConfigurationFactory.create(platform.getDataDirectory(), "messages.yml", MessageConfig())

    private val cache = NotificationCache(api.player(), scope)
    private val listener = NotificationListener(api, configuration, platform, cache)

    fun <C : CloudSender> start(manager: CommandManager<C>) {
        listener.start()
        NotifyCommand(manager, api, configuration, cache, scope).register()
        ConfigWatcher(platform.getDataDirectory().toPath()) { configuration.reload() }.start(scope)
    }

    fun shutdown() {
        listener.stop()
        cache.clear()
        scope.cancel()
        api.close()
    }

    fun onPlayerJoin(sender: CloudSender) {
        cache.load(sender)
    }

    fun onPlayerQuit(id: UUID) {
        cache.unload(id)
    }
}
