package app.simplecloud.plugin.command.shared.command

import app.simplecloud.api.testing.TestCloud
import app.simplecloud.core.shared.config.ConfigurationFactory
import app.simplecloud.plugin.command.shared.config.MessageConfig
import app.simplecloud.plugin.command.shared.config.migration.MessageMigrations
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.nio.file.Files

class TestCommands(private val cloud: TestCloud) {

    private val configuration = ConfigurationFactory.create(
        Files.createTempDirectory("cloud-command").toFile(),
        "messages.yml",
        MessageConfig(),
        MessageMigrations,
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val manager = TestCommandManager()
    private val sender = TestCommandSender()

    fun register() {
        CloudCommand(cloud.api(), configuration, scope, manager).register()
    }

    fun execute(command: String): List<String> {
        sender.clear()
        runCatching { manager.commandExecutor().executeCommand(sender, command).join() }
        return sender.plainMessages()
    }

    fun shutdown() {
        scope.cancel()
    }
}
