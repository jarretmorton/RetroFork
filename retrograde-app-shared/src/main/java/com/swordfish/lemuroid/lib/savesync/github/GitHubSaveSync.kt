package com.swordfish.lemuroid.lib.savesync.github

import android.content.Context
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.saves.SavesManager
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.EmulationTreePaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File
import java.util.concurrent.TimeUnit

/** In-game saves, manual states and button layouts in a private GitHub repo, with every earlier version kept. */
class GitHubSaveSync(
    context: Context,
    private val directoriesManager: DirectoriesManager,
    private val saveSyncManager: SaveSyncManager,
    /** Whether a game is open, even in the background. It holds its save in memory until it is left. */
    private val isGameOpen: () -> Boolean,
) {
    data class TestResult(val fullName: String, val branch: String, val saves: Int)

    data class History(val copies: List<SavedCopy>, val hasMore: Boolean, val isCurrent: Boolean)

    val settings = GitHubSyncSettings(context)

    /** One at a time: a sync, a test of the connection and a restore would trip over each other. */
    private val mutex = Mutex()

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    /** Until someone chooses, whatever was already set up goes on as it was. */
    fun choice(state: GitHubSyncSettings.State = settings.read()): SaveSyncChoice =
        state.choice
            ?: if (saveSyncManager.isConfigured()) SaveSyncChoice.ACCOUNT else SaveSyncChoice.OFF

    /** @return what stopped it, or null. It is recorded for Settings either way. */
    suspend fun sync(): GitHubProblem? =
        exclusively {
            try {
                settings.recordSuccess(engine().sync().conflicts)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "GitHub sync did not finish")
                problemOf(e).also { settings.recordProblem(it) }
            }
        }

    /** Tries what is given, saved or not. Writes nothing that shows: a blob no commit points to. */
    suspend fun test(connection: GitHubConnection): Result<TestResult> =
        attempt {
            val client = GitHubClient(httpClient, connection)
            val repo = client.openRepo()
            val head = client.head() ?: return@attempt TestResult(repo.fullName, connection.branch, 0)
            client.upload("RetroFork connection test".toByteArray())
            val saves = client.files(head.tree).keys.count { it.startsWith("${EmulationTreePaths.SAVES}/") }
            TestResult(repo.fullName, connection.branch, saves)
        }

    /** @param slot the state slot, 1 to 4, or null for the in-game save. */
    suspend fun history(
        game: Game,
        slot: Int?,
        page: Int,
    ): Result<History> =
        attempt {
            val engine = engine()
            val path = pathOf(game, slot)
            val (copies, hasMore) = engine.history(path, page)
            History(copies, hasMore, isCurrent = copies.isNotEmpty() && engine.isCurrent(path))
        }

    /** The picture that was taken with [copy] of a slot, as a JPEG, or null if there is none. */
    suspend fun picture(
        game: Game,
        slot: Int,
        copy: SavedCopy,
    ): ByteArray? =
        attempt {
            val engine = engine()
            picturesOf(game, slot).firstNotNullOfOrNull { engine.contentAt(it, copy.commit) }
        }.getOrNull()

    /** @return whether GitHub has it too already; if not, the next sync sends it. */
    suspend fun restore(
        game: Game,
        slot: Int?,
        copy: SavedCopy,
    ): Result<Boolean> =
        attempt {
            if (isGameOpen()) throw GitHubException(GitHubProblem.GAME_OPEN, "A game is open")
            val path = pathOf(game, slot)
            val extras = slot?.let { picturesOf(game, it) + SlotFiles.metadata(path) }.orEmpty()
            engine().restore(path, copy.commit, extras)
        }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> =
        exclusively {
            try {
                Result.success(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "GitHub did not do that")
                Result.failure(GitHubException(problemOf(e), e.message.orEmpty(), e))
            }
        }

    private suspend fun <T> exclusively(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { mutex.withLock { block() } }

    private suspend fun engine(): GitHubSyncEngine {
        val connection =
            settings.connection() ?: throw GitHubException(GitHubProblem.BAD_TOKEN, "GitHub sync is not set up")
        val job = kotlin.coroutines.coroutineContext
        job.ensureActive()
        val state = settings.read()
        val states =
            if (state.includeStates) {
                mapOf(
                    EmulationTreePaths.STATES to directoriesManager.getStatesDirectory(),
                    SlotFiles.PREVIEWS to directoriesManager.getStatesPreviewDirectory(),
                )
            } else {
                emptyMap()
            }
        return GitHubSyncEngine(
            client = GitHubClient(httpClient, connection),
            folders =
                mapOf(
                    EmulationTreePaths.SAVES to directoriesManager.getSavesDirectory(),
                    EmulationTreePaths.CONFIGS to directoriesManager.getConfigsDirectory(),
                ) + states,
            base = settings.base(connection),
            device = state.details.device,
            beforeReplace = ::setAsideAutomaticState,
            shouldStop = { !job.isActive },
            canReceive = { !isGameOpen() },
        )
    }

    /**
     * A game starts from its automatic state if it has one, which would hide the save that just
     * arrived. It is renamed rather than deleted; the next one set aside replaces it.
     */
    private fun setAsideAutomaticState(path: String) {
        val (folder, system, name) = path.split("/").takeIf { it.size == PATH_PARTS } ?: return
        if (folder != EmulationTreePaths.SAVES) return

        AutomaticStates.setAside(directoriesManager.getStatesDirectory(system), name.substringBeforeLast("."))
    }

    private fun pathOf(
        game: Game,
        slot: Int?,
    ): String {
        val system = EmulationTreePaths.sanitizeSystemId(game.systemId)
        if (slot != null) return SlotFiles.state(system, game.fileName, slot)
        return "${EmulationTreePaths.SAVES}/$system/${SavesManager.getSaveRAMFileName(game)}"
    }

    /** Pictures are kept by core, and which core a state is from is not written down. */
    private fun picturesOf(
        game: Game,
        slot: Int,
    ): List<String> =
        GameSystem.findById(game.systemId).systemCoreConfigs
            .map { SlotFiles.picture(it.coreID.coreName, pathOf(game, slot)) }

    private fun problemOf(e: Exception) = (e as? GitHubException)?.problem ?: GitHubProblem.UNEXPECTED

    private companion object {
        const val PATH_PARTS = 3
    }
}

internal object AutomaticStates {
    /** `Zelda.gba.state` and `Zelda.gba.state.metadata`, for the game whose save is `Zelda.srm`. */
    fun setAside(
        folder: File,
        game: String,
    ) {
        folder.listFiles().orEmpty()
            .filter { it.name.removeSuffix(METADATA).endsWith(STATE) }
            .filter { it.name.removeSuffix(METADATA).removeSuffix(STATE).substringBeforeLast(".") == game }
            .forEach {
                if (!it.renameTo(File(folder, it.name + ASIDE))) Timber.w("Could not set aside %s", it.name)
            }
    }

    private const val STATE = ".state"
    private const val METADATA = ".metadata"
    private const val ASIDE = ".aside"
}
