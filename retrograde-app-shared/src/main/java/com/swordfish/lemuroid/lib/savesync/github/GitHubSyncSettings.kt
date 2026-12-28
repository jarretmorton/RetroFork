package com.swordfish.lemuroid.lib.savesync.github

import android.content.Context
import android.content.SharedPreferences
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/** What saves are synced with. Only ever one at a time. */
enum class SaveSyncChoice {
    GITHUB,

    /** The sign-in of the build itself: OneDrive here, Google Drive in the Play build. */
    ACCOUNT,

    OFF,
}

/** This device's GitHub sync settings, and how the last sync went. None of it is synced. */
class GitHubSyncSettings(context: Context) {
    data class Details(
        /** `Owner/name`. */
        val repository: String = "",
        val branch: String = "",
        /** The last day the token works, as midnight UTC. GitHub does not say, so it is typed in. */
        val tokenExpires: Long? = null,
        val device: String = "",
    )

    data class LastSync(
        /** When a sync last finished, or null. */
        val completedAt: Long? = null,
        /** What stopped the latest one, or null if it finished. */
        val problem: GitHubProblem? = null,
        val conflicts: List<GitHubSyncEngine.Conflict> = emptyList(),
    )

    data class State(
        val choice: SaveSyncChoice? = null,
        val details: Details = Details(),
        val hasToken: Boolean = false,
        val automatic: Boolean = true,
        /** Whether the four state slots go too. Never the automatic state. */
        val includeStates: Boolean = true,
        val lastSync: LastSync = LastSync(),
    ) {
        val isConfigured get() = details.repository.isNotEmpty() && hasToken

        val isInUse get() = choice == SaveSyncChoice.GITHUB && isConfigured

        /** When the token expires, if it is time to say so. */
        val expiryToWarnAbout: Long? get() =
            details.tokenExpires?.takeIf { isInUse && daysUntil(it) <= WARNING_DAYS }
    }

    private val appContext = context.applicationContext
    private val preferences by lazy { SharedPreferencesHelper.getSharedPreferences(appContext) }
    private val tokens by lazy { TokenStore(appContext) }

    fun states(): Flow<State> =
        callbackFlow {
            val listener =
                SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    if (key == null || key.startsWith(PREFIX)) trySend(Unit)
                }
            preferences.registerOnSharedPreferenceChangeListener(listener)
            trySend(Unit)
            awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
        }
            .conflate()
            .map { read() }
            .flowOn(Dispatchers.IO)

    fun read(): State =
        State(
            choice = chosen(),
            details =
                Details(
                    repository = text(REPOSITORY),
                    branch = text(BRANCH),
                    tokenExpires = longOrNull(TOKEN_EXPIRES),
                    device = text(DEVICE),
                ),
            hasToken = token() != null,
            automatic = preferences.getBoolean(AUTOMATIC, true),
            includeStates = preferences.getBoolean(INCLUDE_STATES, true),
            lastSync =
                LastSync(
                    completedAt = longOrNull(COMPLETED_AT),
                    problem = enumOrNull<GitHubProblem>(PROBLEM),
                    conflicts = readConflicts(),
                ),
        )

    /** Just the choice, without opening the token. */
    fun chosen(): SaveSyncChoice? = enumOrNull<SaveSyncChoice>(CHOICE)

    fun token(): String? = tokens.load()

    fun choose(choice: SaveSyncChoice) = edit { putString(CHOICE, choice.name) }

    fun setAutomatic(automatic: Boolean) = edit { putBoolean(AUTOMATIC, automatic) }

    fun setIncludeStates(include: Boolean) = edit { putBoolean(INCLUDE_STATES, include) }

    /** An empty [token] removes the saved one. */
    fun save(
        details: Details,
        token: String,
    ) {
        if (token.isEmpty()) tokens.clear() else tokens.save(token)
        val moved = details.repository != text(REPOSITORY) || details.branch != text(BRANCH)
        edit {
            putString(REPOSITORY, details.repository)
            putString(BRANCH, details.branch)
            putString(DEVICE, details.device)
            putLong(TOKEN_EXPIRES, details.tokenExpires ?: 0L)
            // Only so that the listeners hear of it: the token itself is not a preference.
            putLong(TOKEN_SAVED_AT, System.currentTimeMillis())
            remove(PROBLEM)
            if (moved) {
                remove(COMPLETED_AT)
                remove(CONFLICTS)
            }
        }
    }

    fun forgetToken() {
        tokens.clear()
        edit {
            remove(TOKEN_EXPIRES)
            putLong(TOKEN_SAVED_AT, System.currentTimeMillis())
        }
    }

    /** Also what a factory reset needs, since the token is not in the preferences that clears. */
    fun disconnect() {
        tokens.clear()
        baseFolder().deleteRecursively()
        edit {
            listOf(REPOSITORY, BRANCH, DEVICE, TOKEN_EXPIRES, TOKEN_SAVED_AT, COMPLETED_AT, PROBLEM, CONFLICTS)
                .forEach { remove(it) }
        }
    }

    fun recordSuccess(conflicts: List<GitHubSyncEngine.Conflict>) =
        edit {
            putLong(COMPLETED_AT, System.currentTimeMillis())
            remove(PROBLEM)
            // Kept for a while, or a sync a minute later would wipe them unread.
            if (conflicts.isNotEmpty()) {
                putLong(CONFLICTS_AT, System.currentTimeMillis())
                putString(CONFLICTS, conflicts.joinToString("\n") { "${it.path}|${it.usedDevice.orEmpty()}" })
            }
        }

    fun recordProblem(problem: GitHubProblem) = edit { putString(PROBLEM, problem.name) }

    fun connection(): GitHubConnection? = token()?.let { connection(read().details, it) }

    /** One file per repo and branch, so pointing at another repo starts afresh. */
    internal fun base(connection: GitHubConnection): SyncBase {
        val name = "${connection.owner}/${connection.repo}".lowercase() + "#" + connection.branch
        return FileSyncBase(File(baseFolder(), GitHash.ofBlob(name.toByteArray()) + ".json"))
    }

    private fun baseFolder() = File(appContext.noBackupFilesDir, "github-sync")

    private fun readConflicts(): List<GitHubSyncEngine.Conflict> {
        val age = System.currentTimeMillis() - preferences.getLong(CONFLICTS_AT, 0L)
        if (age > TimeUnit.DAYS.toMillis(CONFLICT_DAYS)) return emptyList()

        return text(CONFLICTS).lines().filter { it.isNotEmpty() }.map {
            GitHubSyncEngine.Conflict(it.substringBeforeLast("|"), it.substringAfterLast("|").ifEmpty { null })
        }
    }

    private fun text(key: String): String = preferences.getString(key, null).orEmpty()

    private fun longOrNull(key: String): Long? = preferences.getLong(key, 0L).takeIf { it > 0L }

    private inline fun <reified T : Enum<T>> enumOrNull(key: String): T? =
        enumValues<T>().firstOrNull { it.name == preferences.getString(key, null) }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) = preferences.edit().apply(block).apply()

    companion object {
        const val DEFAULT_BRANCH = "main"
        const val WARNING_DAYS = 7

        /** How long a conflict stays on the page. In the history it stays for good. */
        private const val CONFLICT_DAYS = 7L

        private const val PREFIX = "retrofork_github_"
        private const val CHOICE = PREFIX + "choice"
        private const val REPOSITORY = PREFIX + "repository"
        private const val BRANCH = PREFIX + "branch"
        private const val DEVICE = PREFIX + "device"
        private const val TOKEN_EXPIRES = PREFIX + "token_expires"
        private const val TOKEN_SAVED_AT = PREFIX + "token_saved_at"
        private const val AUTOMATIC = PREFIX + "automatic"
        private const val INCLUDE_STATES = PREFIX + "include_states"
        private const val COMPLETED_AT = PREFIX + "completed_at"
        private const val PROBLEM = PREFIX + "problem"
        private const val CONFLICTS = PREFIX + "conflicts"
        private const val CONFLICTS_AT = PREFIX + "conflicts_at"

        /** Whole days until [day], a midnight in UTC, counted from today's date on this device. */
        fun daysUntil(
            day: Long,
            now: Long = System.currentTimeMillis(),
        ): Int {
            val today = TimeUnit.MILLISECONDS.toDays(now + TimeZone.getDefault().getOffset(now))
            return (TimeUnit.MILLISECONDS.toDays(day) - today).toInt()
        }

        /** `Owner/name`, also out of a pasted address. Null if it is neither. */
        fun parseRepository(typed: String): String? =
            typed.trim()
                .removePrefix("https://")
                .removePrefix("www.")
                .removePrefix("github.com/")
                .trimEnd('/')
                .removeSuffix(".git")
                .takeIf { Regex("[A-Za-z0-9-]+/[A-Za-z0-9._-]+").matches(it) }

        /** Null when the repository is not one. */
        fun connection(
            details: Details,
            token: String,
        ): GitHubConnection? {
            val (owner, repo) = parseRepository(details.repository)?.split("/") ?: return null
            return GitHubConnection(owner, repo, details.branch.trim().ifEmpty { DEFAULT_BRANCH }, token)
        }
    }
}
