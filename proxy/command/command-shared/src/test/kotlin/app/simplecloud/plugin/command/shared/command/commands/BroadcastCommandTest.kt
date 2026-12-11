package app.simplecloud.plugin.command.shared.command.commands

import app.simplecloud.api.testing.TestCloud
import app.simplecloud.api.testing.player.TestPlayer
import app.simplecloud.plugin.command.shared.command.TestCommands
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import kotlin.test.*

class BroadcastCommandTest {

    private val cloud = TestCloud.create()
    private val commands = TestCommands(cloud)

    @BeforeTest
    fun register() {
        commands.register()
    }

    @AfterTest
    fun close() {
        commands.shutdown()
        cloud.close()
    }

    @Test
    fun `broadcast to a group only reaches its players`() {
        val steve = cloud.createPlayer("Steve").login().join(cloud.createGroup("lobby").startServer())
        val alex = cloud.createPlayer("Alex").login().join(cloud.createGroup("game").startServer())

        val messages = commands.execute("cloud broadcast group lobby <red>Restarting")

        assertTrue(messages.any { "Sent your message to group lobby." in it }, "Unexpected messages $messages")
        cloud.awaitUntil { steve.messages().isNotEmpty() }
        assertEquals(listOf("Restarting"), plainMessages(steve))
        assertTrue(alex.messages().isEmpty())
    }

    @Test
    fun `broadcast to all reaches every player`() {
        val steve = cloud.createPlayer("Steve").login().join(cloud.createGroup("lobby").startServer())
        val alex = cloud.createPlayer("Alex").login().join(cloud.createGroup("game").startServer())

        commands.execute("cloud broadcast all Hello")

        cloud.awaitUntil { steve.messages().isNotEmpty() && alex.messages().isNotEmpty() }
        assertEquals(listOf("Hello"), plainMessages(steve))
        assertEquals(listOf("Hello"), plainMessages(alex))
    }

    @Test
    fun `broadcast to an unknown server is rejected`() {
        val messages = commands.execute("cloud broadcast server lobby-1 Hello")

        assertTrue(messages.any { "Server lobby-1 was not found." in it }, "Unexpected messages $messages")
    }

    private fun plainMessages(player: TestPlayer): List<String> =
        player.messages().map { PlainTextComponentSerializer.plainText().serialize(it) }
}
