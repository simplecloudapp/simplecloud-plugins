package app.simplecloud.plugin.command.shared

import app.simplecloud.api.CloudApi
import app.simplecloud.api.CloudApiOptions
import app.simplecloud.core.shared.command.CloudSender
import app.simplecloud.core.shared.config.ConfigWatcher
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.plugin.command.shared.command.CloudCommand
import app.simplecloud.plugin.command.shared.config.MessageConfig
import app.simplecloud.plugin.command.shared.config.migration.MessageMigrations
import kotlinx.coroutines.*
import org.incendo.cloud.CommandManager
import org.slf4j.LoggerFactory
import java.io.File

class CommandPlugin(private val dir: File) {

    private val logger = LoggerFactory.getLogger(CommandPlugin::class.java)

    private val api = CloudApi.create(CloudApiOptions.builder().component("cloud-command").build())

    private val configuration = ConfigurationFactory.create(dir, "messages.yml", MessageConfig(), MessageMigrations)

    private val scope = CoroutineScope(
        CoroutineName("simplecloud-command") +
            SupervisorJob() +
            Dispatchers.IO +
            CoroutineExceptionHandler { context, exception ->
                logger.error("An error occurred in coroutine ${context[CoroutineName]?.name}", exception)
            },
    )

    fun <C : CloudSender> start(manager: CommandManager<C>) {
        CloudCommand(api, configuration, scope, manager).register()
        ConfigWatcher(dir.toPath()) { configuration.reload() }.start(scope)
    }

    fun shutdown() {
        scope.cancel()
        api.close()
    }
}
