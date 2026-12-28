package com.swordfish.lemuroid.lib.savesync.github

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.CancellationException

/** Two devices and one repo, over real HTTP. */
class GitHubSyncEngineTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val gitHub = PretendGitHub()
    private val server = MockWebServer()
    private lateinit var phone: Device
    private lateinit var tablet: Device

    @Before
    fun setUp() {
        server.dispatcher = gitHub
        server.start()
        phone = Device("Phone")
        tablet = Device("Tablet")
    }

    @After
    fun tearDown() = server.shutdown()

    private inner class Device(
        val name: String,
        val root: File = temporary.newFolder(name),
        val branch: String = "main",
        val token: String = "good-token",
        val repo: String = "saves",
        states: Boolean = true,
    ) {
        val replaced = mutableListOf<String>()
        var stop = false
        var gameOpen = false
        val base = FileSyncBase(File(root, "base.json"))
        val engine =
            GitHubSyncEngine(
                client = GitHubClient(OkHttpClient(), GitHubConnection("me", repo, branch, token), server.url("/")),
                folders =
                    (listOf("saves", "configs") + if (states) listOf("states", "previews") else emptyList())
                        .associateWith { File(root, it) },
                base = base,
                device = name,
                beforeReplace = { replaced += it },
                shouldStop = { stop },
                canReceive = { !gameOpen },
                now = { NOW },
                pause = {},
            )

        fun save(
            content: String,
            at: Long,
            path: String = GAME,
        ) = File(root, path).run {
            parentFile!!.mkdirs()
            writeText(content)
            setLastModified(at)
        }

        fun read(path: String = GAME): String? = File(root, path).takeIf { it.exists() }?.readText()

        fun sync() = engine.sync()
    }

    private fun problemOf(block: () -> Unit) = assertThrows(GitHubException::class.java) { block() }.problem

    @Test
    fun `the first sync fills an empty repo and changes nothing here`() {
        phone.save("one", at = HOUR)
        phone.save("{}", at = HOUR, path = "configs/snes/Game.remap.json")

        assertEquals(2, phone.sync().sent)

        assertEquals("one", gitHub.file(GAME))
        assertEquals("{}", gitHub.file("configs/snes/Game.remap.json"))
        assertTrue("README.md" in gitHub.paths())
        assertTrue(phone.replaced.isEmpty())
    }

    @Test
    fun `with a game open it sends every save and replaces nothing`() {
        phone.save("one", at = HOUR)
        phone.sync()
        tablet.sync()

        phone.gameOpen = true
        listOf("two", "three").forEachIndexed { index, content ->
            phone.save(content, at = (index + 2) * HOUR)
            assertEquals(1, phone.sync().sent)
            assertEquals(content, gitHub.file(GAME))
        }

        tablet.sync()
        tablet.save("four", at = 5 * HOUR)
        tablet.sync()
        assertEquals(0, phone.sync().received)
        assertEquals("three", phone.read())

        phone.save("older", at = 4 * HOUR)
        assertEquals(GitHubSyncEngine.Result(), phone.sync())
        assertEquals("four", gitHub.file(GAME))

        phone.gameOpen = false
        assertEquals(1, phone.sync().conflicts.size)
        assertEquals("four", phone.read())
    }

    private fun Device.saveSlot(
        content: String,
        at: Long,
    ) {
        save(content, at, SLOT)
        save("details of $content", at, "$SLOT.metadata")
        save("picture of $content", at, PICTURE)
    }

    @Test
    fun `slots reach the other device with their date, and the automatic state never leaves`() {
        phone.saveSlot("one", at = HOUR)
        phone.save("auto", at = HOUR, path = "states/n64/Star Racer.z64.state")
        phone.save("auto", at = HOUR, path = "states/n64/Star Racer.z64.state.metadata")
        gitHub.commit("states/n64/Other.z64.state", "not ours to take")

        assertEquals(3, phone.sync().sent)
        assertEquals(3, tablet.sync().received)

        assertEquals("one", tablet.read(SLOT))
        assertEquals("details of one", tablet.read("$SLOT.metadata"))
        assertEquals("picture of one", tablet.read(PICTURE))
        assertEquals(HOUR, File(tablet.root, SLOT).lastModified())
        assertNull(tablet.read("states/n64/Other.z64.state"))
        assertFalse(gitHub.paths().any { it.startsWith("states/n64/Star Racer.z64.state") })
    }

    @Test
    fun `an old slot comes back with its picture`() {
        phone.saveSlot("one", at = HOUR)
        // Enough to need a second commit, which the picture must not end up in.
        repeat(45) { phone.save("game $it", at = HOUR, path = "saves/snes/Game $it.srm") }
        phone.sync()
        phone.saveSlot("two", at = 2 * HOUR)
        phone.sync()

        val oldest = phone.engine.history(SLOT).first.last()
        assertEquals("picture of one", String(phone.engine.contentAt(PICTURE, oldest.commit)!!))
        phone.engine.restore(
            SLOT,
            oldest.commit,
            extras = listOf("$SLOT.metadata", PICTURE, "previews/other/x.slot1.jpg"),
        )

        tablet.sync()
        listOf(phone, tablet).forEach {
            assertEquals("one", it.read(SLOT))
            assertEquals("details of one", it.read("$SLOT.metadata"))
            assertEquals("picture of one", it.read(PICTURE))
        }
        assertEquals(listOf(true, false, false), phone.engine.history(SLOT).first.map { it.restored })
    }

    @Test
    fun `a slot saved on two devices is one conflict, and stays in one piece`() {
        phone.saveSlot("start", at = HOUR)
        phone.sync()
        tablet.sync()
        phone.saveSlot("phone", at = 2 * HOUR)
        tablet.saveSlot("tablet", at = 3 * HOUR)
        tablet.sync()

        assertEquals(listOf(GitHubSyncEngine.Conflict(SLOT, "Tablet")), phone.sync().conflicts)
        assertEquals("tablet", phone.read(SLOT))
        assertEquals("details of tablet", phone.read("$SLOT.metadata"))
        assertEquals("picture of tablet", phone.read(PICTURE))
    }

    @Test
    fun `with states left out they neither go nor come`() {
        phone.saveSlot("one", at = HOUR)
        phone.sync()
        val without = Device("Without", states = false)
        without.saveSlot("mine", at = 2 * HOUR)

        assertEquals(GitHubSyncEngine.Result(), without.sync())
        assertEquals("mine", without.read(SLOT))
        assertEquals("one", gitHub.file(SLOT))
    }

    @Test
    fun `a big file arrives whole, and one too big is left alone`() {
        phone.save("x".repeat(100_001), at = HOUR, path = SLOT)
        phone.sync()
        tablet.sync()
        assertEquals(100_001, tablet.read(SLOT)?.length)

        RandomAccessFile(File(phone.root, SLOT), "rw").use { it.setLength(31L * 1024 * 1024) }
        assertEquals(GitHubSyncEngine.Result(), phone.sync())
        assertEquals(31L * 1024 * 1024, File(phone.root, SLOT).length())
    }

    /** Seen on a phone: replacing a file left it with the time of the one before. */
    @Test
    fun `a changed file whose time stood still is dated by the sync`() {
        phone.save("one", at = HOUR)
        phone.sync()
        phone.save("two", at = HOUR)
        phone.sync()

        assertEquals(listOf(NOW, HOUR), phone.engine.history(GAME).first.map { it.savedAt })
    }

    @Test
    fun `two different saves with the same date are both in the history`() {
        val message = "Phone: Star Racer.srm\n\n$GAME | 2026-12-28T08:30:30Z | Phone\n"
        gitHub.commit(GAME, "one", message)
        gitHub.commit(GAME, "two", message)

        assertEquals(2, phone.engine.history(GAME).first.size)
    }

    @Test
    fun `names with spaces, brackets and signs survive`() {
        val path = "saves/gba/100% Game #1 (U) [!] + ? 5%20.srm"
        phone.save("one", at = HOUR, path = path)
        phone.sync()
        phone.save("two", at = 2 * HOUR, path = path)
        phone.sync()
        tablet.sync()

        assertEquals("two", tablet.read(path))
        val oldest = tablet.engine.history(path).first.last()
        tablet.engine.restore(path, oldest.commit)
        assertEquals("one", gitHub.file(path))
    }

    @Test
    fun `a save reaches the other device, and its next one comes back`() {
        phone.save("one", at = HOUR)
        phone.sync()
        assertEquals(1, tablet.sync().received)
        assertEquals("one", tablet.read())
        assertEquals("newer than an old automatic state", NOW, File(tablet.root, GAME).lastModified())

        tablet.save("two", at = 2 * HOUR)
        tablet.sync()
        phone.sync()
        assertEquals("two", phone.read())
        assertEquals(listOf(GAME), phone.replaced)
    }

    @Test
    fun `nothing changed sends nothing`() {
        phone.save("one", at = HOUR)
        phone.sync()
        val commits = gitHub.log().size
        gitHub.requests.clear()

        assertEquals(GitHubSyncEngine.Result(), phone.sync())

        assertEquals(commits, gitHub.log().size)
        assertTrue(gitHub.requests.all { it.startsWith("GET") })
    }

    /** What goes wrong with OneDrive: closing a game renews its save's time without changing it. */
    @Test
    fun `an old save that was only opened does not replace newer progress`() {
        phone.save("one", at = HOUR)
        phone.sync()
        tablet.sync()
        phone.save("two", at = 2 * HOUR)
        phone.sync()

        tablet.save("one", at = 50 * HOUR)
        val result = tablet.sync()

        assertEquals("two", tablet.read())
        assertEquals("two", gitHub.file(GAME))
        assertTrue(result.conflicts.isEmpty())
    }

    @Test
    fun `a device joining with an old save takes the newer one`() {
        phone.save("one", at = HOUR)
        phone.sync()
        phone.save("two", at = 2 * HOUR)
        phone.sync()

        tablet.save("one", at = 50 * HOUR)
        tablet.sync()

        assertEquals("two", tablet.read())
        assertEquals("two", gitHub.file(GAME))
    }

    @Test
    fun `both changed and ours is later - ours is used, theirs is in the history`() {
        bothChange(phoneAt = 3 * HOUR, tabletAt = 2 * HOUR)

        val result = phone.sync()

        assertEquals(listOf(GitHubSyncEngine.Conflict(GAME, "Phone")), result.conflicts)
        assertEquals("phone", phone.read())
        assertEquals("phone", gitHub.file(GAME))
        assertEquals(listOf("Phone", "Tablet", "Phone"), phone.engine.history(GAME).first.map { it.device })
        tablet.sync()
        assertEquals("phone", tablet.read())
    }

    @Test
    fun `both changed and theirs is later - theirs is used, ours is in the history`() {
        bothChange(phoneAt = 2 * HOUR, tabletAt = 3 * HOUR)

        val result = phone.sync()

        assertEquals(listOf(GitHubSyncEngine.Conflict(GAME, "Tablet")), result.conflicts)
        assertEquals("tablet", phone.read())
        assertEquals("tablet", gitHub.file(GAME))
        val history = phone.engine.history(GAME).first
        assertEquals(listOf("Tablet", "Phone", "Phone"), history.map { it.device })
        assertEquals(listOf(3 * HOUR, 2 * HOUR, HOUR), history.map { it.savedAt })
        assertTrue(phone.engine.isCurrent(GAME))

        phone.engine.restore(GAME, history[1].commit)
        assertEquals("phone", phone.read())
        assertEquals(GitHubSyncEngine.Result(received = 1), tablet.sync())
        assertEquals("phone", tablet.read())
    }

    private fun bothChange(
        phoneAt: Long,
        tabletAt: Long,
    ) {
        phone.save("start", at = HOUR)
        phone.sync()
        tablet.sync()
        phone.save("phone", at = phoneAt)
        tablet.save("tablet", at = tabletAt)
        tablet.sync()
    }

    @Test
    fun `deleting on one side does not delete on the other`() {
        phone.save("one", at = HOUR)
        phone.sync()
        File(phone.root, GAME).delete()
        phone.sync()
        assertEquals("one", phone.read())

        gitHub.commit(GAME, null)
        phone.sync()
        assertEquals("one", phone.read())
        assertEquals("one", gitHub.file(GAME))
    }

    @Test
    fun `another device getting there first is noticed and nothing is lost`() {
        phone.save("one", at = HOUR)
        phone.sync()
        phone.save("two", at = 2 * HOUR)
        gitHub.beforeBranchMoves = { gitHub.commit("saves/gba/Other.srm", "other") }

        assertEquals(1, phone.sync().sent)

        assertEquals("two", gitHub.file(GAME))
        assertEquals("other", gitHub.file("saves/gba/Other.srm"))
        assertEquals("other", phone.read("saves/gba/Other.srm"))
    }

    @Test
    fun `offline changes go up later`() {
        phone.save("one", at = HOUR)
        gitHub.offline = true
        assertEquals(GitHubProblem.OFFLINE, problemOf { phone.sync() })
        gitHub.offline = false
        phone.sync()
        assertEquals("one", gitHub.file(GAME))
    }

    @Test
    fun `a first sync cut short keeps what it sent and carries on`() {
        repeat(100) { phone.save("game $it", at = HOUR, path = "saves/snes/Game $it.srm") }
        // One to start the repo, then a full batch: 40 files, a tree, a commit and the branch.
        gitHub.writesLeft = 1 + 43 + 10
        assertEquals(GitHubProblem.RATE_LIMITED, problemOf { phone.sync() })
        assertEquals(40, gitHub.paths().count { it.startsWith("saves/") })

        gitHub.writesLeft = Int.MAX_VALUE
        assertEquals(60, phone.sync().sent)
        assertEquals(100, tablet.sync().received)
    }

    @Test
    fun `going back to an older save keeps the one in use`() {
        phone.save("one", at = HOUR)
        phone.sync()
        phone.save("two", at = 2 * HOUR)
        phone.sync()
        phone.save("three", at = 3 * HOUR)

        val oldest = phone.engine.history(GAME).first.last()
        assertFalse("three was not sent yet", phone.engine.isCurrent(GAME))
        assertTrue(phone.engine.restore(GAME, oldest.commit))

        assertEquals("one", phone.read())
        assertEquals("one", gitHub.file(GAME))
        val history = phone.engine.history(GAME).first
        assertEquals(listOf(NOW, 3 * HOUR, 2 * HOUR, HOUR), history.map { it.savedAt })
        assertEquals(listOf(true, false, false, false), history.map { it.restored })

        phone.engine.restore(GAME, history[1].commit)
        assertEquals("three", phone.read())
    }

    @Test
    fun `restoring offline changes nothing`() {
        phone.save("one", at = HOUR)
        phone.sync()
        phone.save("two", at = 2 * HOUR)
        gitHub.offline = true
        problemOf { phone.engine.restore(GAME, "commit1") }
        assertEquals("two", phone.read())
    }

    @Test
    fun `a game about to start stops the sync before it touches a save`() {
        phone.save("one", at = HOUR)
        phone.sync()
        tablet.stop = true
        assertThrows(CancellationException::class.java) { tablet.sync() }
        assertNull(tablet.read())
    }

    @Test
    fun `a change made on github comes in`() {
        phone.save("one", at = HOUR)
        phone.sync()
        gitHub.commit(GAME, "by hand")
        phone.sync()
        assertEquals("by hand", phone.read())
        assertNull(phone.engine.history(GAME).first.first().device)
    }

    @Test
    fun `files that are not saves, or point elsewhere, are left alone`() {
        gitHub.commit("saves/../../escape.srm", "bad")
        gitHub.commit("notes/today.md", "mine")
        gitHub.commit("saves/snes/Game.srm.new", "half")
        phone.save("half", at = HOUR, path = "saves/snes/Other.srm.new")

        assertEquals(GitHubSyncEngine.Result(), phone.sync())
        assertFalse(File(phone.root.parentFile, "escape.srm").exists())
    }

    @Test
    fun `what can go wrong is told apart`() {
        phone.save("one", at = HOUR)
        phone.sync()
        val other = temporary.newFolder("other")

        assertEquals(GitHubProblem.BAD_TOKEN, problemOf { Device("X", other, token = "old").sync() })
        assertEquals(GitHubProblem.NO_REPO, problemOf { Device("X", other, repo = "typo").sync() })
        assertEquals(GitHubProblem.NO_BRANCH, problemOf { Device("X", other, branch = "typo").sync() })

        phone.save("two", at = 2 * HOUR)
        gitHub.canWrite = false
        assertEquals(GitHubProblem.READ_ONLY_TOKEN, problemOf { phone.sync() })
        gitHub.canWrite = true

        gitHub.requests.clear()
        gitHub.isPrivate = false
        assertEquals(GitHubProblem.PUBLIC_REPO, problemOf { phone.sync() })
        assertEquals("nothing past the first question", 1, gitHub.requests.size)
    }

    @Test
    fun `an empty repo only starts on its default branch`() {
        assertEquals(
            GitHubProblem.EMPTY_REPO_OTHER_BRANCH,
            problemOf { Device("X", temporary.newFolder("x"), branch = "saves").sync() },
        )
    }

    @Test
    fun `hashes are the ones git gives`() {
        assertEquals("e69de29bb2d1d6434b8b29ae775ad8c2e48c5391", GitHash.ofBlob(ByteArray(0)))
        assertEquals("ce013625030ba8dba906f756967f9e9ca394464a", GitHash.ofBlob("hello\n".toByteArray()))
    }

    private companion object {
        const val GAME = "saves/snes/Star Racer.srm"
        const val SLOT = "states/n64/Star Racer.z64.slot1"
        const val PICTURE = "previews/mupen64plus/Star Racer.z64.slot1.jpg"
        const val HOUR = 3_600_000L
        const val NOW = 1_800_000_000_000L
    }
}
