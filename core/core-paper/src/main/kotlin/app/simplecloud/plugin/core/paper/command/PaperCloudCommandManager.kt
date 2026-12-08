package app.simplecloud.plugin.core.paper.command

import io.papermc.paper.plugin.bootstrap.BootstrapContext
import org.incendo.cloud.execution.ExecutionCoordinator
import org.incendo.cloud.paper.PaperCommandManager

/** Creates command managers for Paper plugins. */
object PaperCloudCommandManager {

    /**
     * Creates a [PaperCommandManager] using [PaperCloudSender]s. Must be called in the plugin bootstrap, commands
     * must be registered there too, and [PaperCommandManager.Bootstrapped.onEnable] must be called in onEnable.
     */
    fun create(
        context: BootstrapContext,
        coordinator: ExecutionCoordinator<PaperCloudSender> = ExecutionCoordinator.asyncCoordinator(),
    ): PaperCommandManager.Bootstrapped<PaperCloudSender> = PaperCommandManager.builder(PaperCloudSenderMapper)
        .executionCoordinator(coordinator)
        .buildBootstrapped(context)
}
