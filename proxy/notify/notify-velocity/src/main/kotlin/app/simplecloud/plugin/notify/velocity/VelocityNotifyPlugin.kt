package app.simplecloud.plugin.notify.velocity

import app.simplecloud.core.velocity.command.VelocityCloudCommandManager
import app.simplecloud.plugin.notify.shared.BuildConstants
import app.simplecloud.plugin.notify.shared.NotifyPlugin
import app.simplecloud.plugin.notify.velocity.listener.NotifyConnectionListener
import app.simplecloud.plugin.notify.velocity.platform.VelocityPlatformImpl
import com.google.inject.Inject
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent
import com.velocitypowered.api.plugin.Dependency
import com.velocitypowered.api.plugin.Plugin
import com.velocitypowered.api.plugin.annotation.DataDirectory
import com.velocitypowered.api.proxy.ProxyServer
import java.nio.file.Path

@Plugin(
    id = "simplecloud-notify",
    name = "simplecloud-notify",
    version = BuildConstants.VERSION,
    authors = ["rlqu"],
    description = "An ingame plugin that notifies about v3 server changes",
    url = "https://github.com/simplecloudapp/notify-plugin",
    dependencies = [
        Dependency(id = "simplecloud-api"),
    ],
)
class VelocityNotifyPlugin @Inject constructor(
    @DataDirectory dataDirectory: Path,
    private val server: ProxyServer,
) {

    private val notify = NotifyPlugin(VelocityPlatformImpl(dataDirectory, server))

    @Subscribe
    fun onProxyInitialize(event: ProxyInitializeEvent) {
        notify.start(VelocityCloudCommandManager.create(this, server))
        server.eventManager.register(this, NotifyConnectionListener(notify))
    }

    @Subscribe
    fun onProxyShutdown(event: ProxyShutdownEvent) {
        notify.shutdown()
    }
}
