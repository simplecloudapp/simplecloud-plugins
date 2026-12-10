package app.simplecloud.plugin.command.shared

import app.simplecloud.api.CloudApi
import app.simplecloud.api.CloudApiOptions
import app.simplecloud.core.shared.config.ConfigWatcher
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.plugin.command.shared.config.MessageConfig
import app.simplecloud.plugin.command.shared.config.migration.MessageMigrations
import app.simplecloud.plugin.command.shared.utilities.Formatter
import kotlinx.coroutines.*
import org.slf4j.LoggerFactory
import java.io.File
import java.util.concurrent.atomic.AtomicReference

class CommandPlugin(
    private val dir: File,
    val api: CloudApi = CloudApi.create(CloudApiOptions.builder().component("cloud-command").build()),
) {

    private val logger = LoggerFactory.getLogger(CommandPlugin::class.java)

    val configuration = ConfigurationFactory.create(dir, "messages.yml", MessageConfig(), MessageMigrations)
    val config: MessageConfig get() = configuration.get()
    private val formatterCache = AtomicReference<Formatter?>()

    val formatter: Formatter
        get() {
            val format = config.format
            val cached = formatterCache.get()
            if (cached != null && cached.format == format) return cached
            val created = Formatter(format)
            formatterCache.set(created)
            return created
        }

    // coroutine scope used for commands
    val scope = CoroutineScope(
        CoroutineName("simplecloud-command") +
            SupervisorJob() +
            Dispatchers.IO +
            CoroutineExceptionHandler { context, exception ->
                logger.error("An error occurred in coroutine ${context[CoroutineName]?.name}", exception)
            },
    )

    fun start() {
        ConfigWatcher(dir.toPath()) { configuration.reload() }.start(scope)
    }

    fun shutdown() {
        scope.cancel()
        api.close()
    }
}
