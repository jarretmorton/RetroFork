package com.swordfish.lemuroid.lib.savesync.github

import timber.log.Timber
import java.io.File
import java.util.concurrent.CancellationException

/**
 * Keeps a few folders and a repo the same, and never loses a copy doing it.
 *
 * Each file is compared three ways: what it is here, what it is in the repo, and what it was when
 * the two last agreed. If one side changed, that side wins. If both did, the later save is used,
 * and the other is put in the repo's history first. A file missing on one side is copied back
 * rather than deleted on the other, unless it is a state someone deleted in the app.
 */
class GitHubSyncEngine(
    private val client: GitHubClient,
    /** The repo's top folders, and where each is on this device. */
    private val folders: Map<String, File>,
    private val base: SyncBase,
    device: String,
    /** Called just before a file here is replaced by another version. */
    private val beforeReplace: (path: String) -> Unit = {},
    /** Whether to give up, asked before each file: a game may be about to open one. */
    private val shouldStop: () -> Boolean = { false },
    /** Whether files here may be replaced. If not, the sync only sends, and leaves the rest for later. */
    private val canReceive: () -> Boolean = { true },
    /**
     * Whether earlier versions stay in the repo. If not, it holds the latest of each file and
     * nothing else, and when both sides changed the later one is all that is left.
     */
    private val keepsHistory: Boolean = true,
    private val now: () -> Long = System::currentTimeMillis,
    private val pause: (millis: Long) -> Unit = Thread::sleep,
) {
    data class Conflict(val path: String, val usedDevice: String?)

    data class Result(
        val sent: Int = 0,
        val received: Int = 0,
        val conflicts: List<Conflict> = emptyList(),
    )

    private val device = CommitMessage.cleanDevice(device)

    private class LocalFile(
        val file: File,
        val sha: String,
        val savedAt: Long,
        /** More than GitHub takes in one piece. Left alone on both sides. */
        val isTooBig: Boolean,
    )

    /** A version from the repo that stays in use, though this device's own goes in before it. */
    private class Winner(val sha: String, val copy: SavedCopy)

    private class Upload(val path: String, val local: LocalFile, val winner: Winner? = null)

    private class Download(val path: String, val sha: String, val expected: String?)

    private class Plan {
        val uploads = mutableListOf<Upload>()
        val downloads = mutableListOf<Download>()
        val conflicts = mutableListOf<Conflict>()

        /** Deleted on another device, by path, with what they should still hold here. */
        val removals = mutableMapOf<String, String>()

        fun addConflict(
            path: String,
            usedDevice: String?,
        ) {
            if (!SlotFiles.isExtra(path)) conflicts += Conflict(path, usedDevice)
        }

        fun keepOnlySending() {
            val postponed = downloads.map { it.path }.toSet()
            uploads.removeAll { it.path in postponed }
            conflicts.removeAll { it.path in postponed }
            downloads.clear()
            removals.clear()
        }
    }

    /** @param restored a file that was just put back to an older version, to say so in the history. */
    fun sync(restored: String? = null): Result {
        var total = Result()
        repeat(MAX_ROUNDS) { round ->
            try {
                val result = syncOnce(restored) { total = total.copy(sent = total.sent + it) }
                return result.copy(sent = total.sent)
            } catch (e: GitHubException) {
                if (e.problem != GitHubProblem.BRANCH_MOVED || round == MAX_ROUNDS - 1) throw e
                Timber.i("GitHub sync: starting over: %s", e.message)
            }
        }
        error("Unreachable")
    }

    private fun syncOnce(
        restored: String?,
        onSent: (Int) -> Unit,
    ): Result {
        val repo = client.openRepo()
        var head = if (keepsHistory) client.head() ?: startRepo(repo) else client.headIfAny()
        val everything = head?.let { client.files(it.tree) }.orEmpty()
        val remote = everything.filter { (path, file) -> isOurs(path) && file.size > 0 }
        val local = scan()
        val agreed = base.load().toMutableMap()

        val plan = plan(local, remote, agreed, CommitMessage.deletedIn(head?.message.orEmpty()))
        if (!canReceive()) plan.keepOnlySending()
        base.save(agreed)
        Timber.i(
            "GitHub sync: %d here, %d in the repo, %d to send, %d to receive",
            local.size,
            remote.size,
            plan.uploads.size,
            plan.downloads.size,
        )

        val slowly = plan.uploads.size > UPLOADS_BEFORE_PACING
        batches(plan.uploads).forEach { batch ->
            head = send(batch, head, restored, slowly)
            batch.forEach { agreed[it.path] = it.local.sha }
            base.save(agreed)
            onSent(batch.size)
        }

        plan.removals.forEach { (path, expected) -> remove(path, expected, agreed) }
        val received = plan.downloads.count { receive(it, agreed) }
        return Result(received = received, conflicts = plan.conflicts)
    }

    /** The files of one slot stay together, so that no device ever gets half of one. */
    private fun batches(uploads: List<Upload>): List<List<Upload>> {
        val batches = mutableListOf<MutableList<Upload>>()
        uploads.groupBy { SlotFiles.group(it.path) }.values.forEach { group ->
            val last = batches.lastOrNull()
            if (last != null && last.size + group.size <= FILES_PER_COMMIT) {
                last += group
            } else {
                batches += group.toMutableList()
            }
        }
        return batches
    }

    private fun startRepo(repo: GitHubClient.RepoInfo): GitHubClient.Head {
        if (!client.isOnBranch(repo.defaultBranch)) {
            throw GitHubException(GitHubProblem.EMPTY_REPO_OTHER_BRANCH, "The empty repo starts on another branch")
        }
        client.startEmptyRepo(README)
        return client.head() ?: throw GitHubException(GitHubProblem.UNEXPECTED, "The repo is still empty")
    }

    private fun plan(
        local: Map<String, LocalFile>,
        remote: Map<String, GitHubClient.RemoteFile>,
        agreed: MutableMap<String, String>,
        deleted: Set<String>,
    ): Plan {
        val plan = Plan()
        // One saved again since is a new state, and stays with all its files.
        val savedAgain =
            local.filter {
                    (path, file) ->
                file.sha != agreed[path]
            }.keys.map { SlotFiles.group(it) }.toSet()
        (local.keys + remote.keys).sorted().forEach { path ->
            val here = local[path]
            if (here?.isTooBig == true) return@forEach
            val there = remote[path]?.sha
            when {
                here == null -> plan.downloads += Download(path, there!!, null)
                there == null && !keepsHistory && path in deleted && SlotFiles.group(path) !in savedAgain ->
                    plan.removals[path] = here.sha
                there == null -> plan.uploads += Upload(path, here)
                here.sha == there -> agreed[path] = there
                here.sha == agreed[path] -> plan.downloads += Download(path, there, here.sha)
                there == agreed[path] -> plan.uploads += Upload(path, credibleDate(path, here))
                agreed[path] == null && isOldVersion(path, here.sha) ->
                    plan.downloads += Download(path, there, here.sha)
                else -> planConflict(plan, path, here, there)
            }
        }
        return plan
    }

    /**
     * A file that changed since the repo's version was saved later than it, whatever its own time
     * says: some phones leave that as it was when a file is replaced.
     */
    private fun credibleDate(
        path: String,
        here: LocalFile,
    ): LocalFile {
        if (SlotFiles.isExtra(path)) return here
        val last = client.commits(path, 1).firstOrNull()?.let { CommitMessage.read(path, it) } ?: return here
        return if (here.savedAt > last.savedAt) here else LocalFile(here.file, here.sha, now(), here.isTooBig)
    }

    /**
     * Whether what is here is something the repo has already moved on from, as on a device joining
     * with last month's save. Its time says nothing: opening the game was enough to renew it.
     */
    private fun isOldVersion(
        path: String,
        sha: String,
    ): Boolean = client.commits(path, VERSIONS_TO_CHECK).any { client.fileAt(path, it.sha) == sha }

    private fun planConflict(
        plan: Plan,
        path: String,
        here: LocalFile,
        there: String,
    ) {
        val copy =
            client.commits(path, 1).firstOrNull()?.let { CommitMessage.read(path, it) }
                ?: SavedCopy("", 0L, null, false)

        if (here.savedAt >= copy.savedAt) {
            // Theirs is in the history already, if there is one, so ours can simply go on top.
            plan.uploads += Upload(path, here)
            plan.addConflict(path, device)
        } else {
            if (keepsHistory) plan.uploads += Upload(path, here, Winner(there, copy))
            plan.downloads += Download(path, there, here.sha)
            plan.addConflict(path, copy.device)
        }
    }

    /**
     * One commit for the batch. Where the repo's version stays in use there is a second commit
     * putting it back, and the branch moves past both at once, so no device ever sees the first.
     */
    private fun send(
        batch: List<Upload>,
        head: GitHubClient.Head?,
        restored: String?,
        slowly: Boolean,
    ): GitHubClient.Head {
        val blobs =
            batch.associate { upload ->
                stopIfAsked()
                if (slowly) pause(PACE_MILLIS)
                val content = upload.local.file.readBytes()
                if (GitHash.ofBlob(content) != upload.local.sha) {
                    throw GitHubException(GitHubProblem.BRANCH_MOVED, "A file changed while it was being sent")
                }
                upload.path to client.upload(content)
            }
        val entries =
            batch.map { CommitMessage.Entry(it.path, it.local.savedAt, device, it.path == restored) }
        if (!keepsHistory) {
            // It says what the branch is, and keeps it from ever being empty, which GitHub refuses.
            val readme =
                if (head == null) {
                    mapOf(
                        "README.md" to client.upload(STATES_README.toByteArray()),
                    )
                } else {
                    emptyMap()
                }
            return replaceAll(entries, client.createTree(head?.tree, blobs + readme), head)
        }

        var tree = client.createTree(head?.tree, blobs)
        var commit = client.createCommit(CommitMessage.write(device, entries), tree, head?.commit)

        val winners = batch.mapNotNull { upload -> upload.winner?.let { upload.path to it } }
        if (winners.isNotEmpty()) {
            tree = client.createTree(tree, winners.associate { (path, winner) -> path to winner.sha })
            val kept =
                winners.map { (path, winner) ->
                    CommitMessage.Entry(path, winner.copy.savedAt, winner.copy.device ?: "GitHub", winner.copy.restored)
                }
            commit = client.createCommit(CommitMessage.write(device, kept), tree, commit)
        }

        client.moveBranch(commit)
        return GitHubClient.Head(commit, tree)
    }

    /** The one commit of a branch without history, which so has to tell the date of every file. */
    private fun replaceAll(
        entries: List<CommitMessage.Entry>,
        tree: String,
        head: GitHubClient.Head?,
    ): GitHubClient.Head {
        val others = CommitMessage.linesWithout(entries.map { it.path }.toSet(), head?.message.orEmpty())
        val message = CommitMessage.write(device, entries, others)
        val commit = client.createCommit(message, tree, parent = null)
        client.replaceBranch(commit, head)
        return GitHubClient.Head(commit, tree, message)
    }

    /**
     * Deletes the files of a slot, [state] and [extras], here and in the repo. The commit says so,
     * which is how the other devices know to delete theirs instead of sending it again.
     *
     * If another device has saved a different state there that has not come in yet, that one stays,
     * and the next sync brings it: nobody has seen it here, so nobody meant to delete it.
     */
    fun deleteSlot(
        state: String,
        extras: List<String>,
    ) {
        check(!keepsHistory) { "Only states can be deleted" }
        val paths = listOf(state) + extras
        repeat(MAX_ROUNDS) { round ->
            try {
                deleteInRepo(state, paths)
                stopIfAsked()
                val agreed = base.load().toMutableMap()
                paths.forEach { path ->
                    shaOf(fileFor(path))?.let { remove(path, it, agreed) }
                    agreed.remove(path)
                }
                base.save(agreed)
                return
            } catch (e: GitHubException) {
                if (e.problem != GitHubProblem.BRANCH_MOVED || round == MAX_ROUNDS - 1) throw e
            }
        }
    }

    private fun deleteInRepo(
        state: String,
        paths: List<String>,
    ) {
        client.openRepo()
        val head = client.headIfAny() ?: return
        val remote = client.files(head.tree)
        val there = remote[state]?.sha
        if (there != null && there != shaOf(fileFor(state)) && there != base.load()[state]) return

        val gone = paths.filter { it in remote }
        if (gone.isEmpty()) return
        val tree = client.createTree(head.tree, gone.associateWith { null })
        replaceAll(gone.map { CommitMessage.Entry(it, now(), device, deleted = true) }, tree, head)
    }

    private fun remove(
        path: String,
        expected: String,
        agreed: MutableMap<String, String>,
    ) {
        stopIfAsked()
        val file = fileFor(path)
        if (!canReceive() || shaOf(file) != expected) return
        if (!file.delete()) throw GitHubException(GitHubProblem.UNEXPECTED, "Could not delete a file")
        agreed.remove(path)
        base.save(agreed)
    }

    private fun receive(
        download: Download,
        agreed: MutableMap<String, String>,
    ): Boolean {
        stopIfAsked()
        val content = client.download(download.sha)
        stopIfAsked()
        // A game may have been opened since the sync began.
        if (!canReceive()) return false

        val file = fileFor(download.path)
        if (shaOf(file) != download.expected) {
            // Saved again since the sync began. The next one compares it properly.
            Timber.i("GitHub sync: left alone, it just changed: %s", download.path)
            return false
        }
        replace(download.path, file, content, savedAtOf(download.path))
        agreed[download.path] = download.sha
        base.save(agreed)
        return true
    }

    /** A slot is picked by its date, so that has to be when it was saved and not when it arrived. */
    private fun savedAtOf(path: String): Long {
        if (!SlotFiles.isState(path)) return now()
        val copy = client.commits(path, 1).firstOrNull()?.let { CommitMessage.read(path, it) }
        return copy?.savedAt?.takeIf { it in 1..now() } ?: now()
    }

    private fun replace(
        path: String,
        file: File,
        content: ByteArray,
        savedAt: Long = now(),
    ) {
        beforeReplace(path)
        file.parentFile?.mkdirs()
        file.replaceWith(content)
        // Now, not when it was saved: this is what makes it outrank an older automatic state.
        file.setLastModified(savedAt)
    }

    /** The versions of [path] in the repo, newest first, without deleted ones, and whether there are more pages. */
    fun history(
        path: String,
        page: Int = 1,
    ): Pair<List<SavedCopy>, Boolean> {
        client.openRepo()
        val commits = client.commits(path, HISTORY_PAGE, page)
        val deleted = client.head()?.let { deletedLines(it) }.orEmpty().toSet()
        // Repeats go first, or deleting one would bring out the other.
        val copies =
            withoutRepeats(path, commits.map { CommitMessage.read(path, it) })
                .filterNot { deletedLine(path, it.commit) in deleted }
        return copies to (commits.size == HISTORY_PAGE)
    }

    /**
     * Takes one version of [path] out of the history on every device. Git can't drop a single old
     * commit without rewriting all that came after it, so the repo keeps the content and a list of
     * what is no longer shown. The newest version is what the devices sync, so it can't go.
     */
    fun delete(
        path: String,
        commit: String,
    ) {
        repeat(MAX_ROUNDS) { round ->
            try {
                return deleteOnce(path, commit)
            } catch (e: GitHubException) {
                if (e.problem != GitHubProblem.BRANCH_MOVED || round == MAX_ROUNDS - 1) throw e
            }
        }
    }

    private fun deleteOnce(
        path: String,
        commit: String,
    ) {
        client.openRepo()
        val head = client.head() ?: throw GitHubException(GitHubProblem.UNEXPECTED, "The repo is empty")
        if (client.commits(path, 1).firstOrNull()?.sha == commit) {
            throw GitHubException(GitHubProblem.UNEXPECTED, "The newest version can't be deleted")
        }
        val lines = deletedLines(head)
        val line = deletedLine(path, commit)
        if (line in lines) return

        stopIfAsked()
        val blob = client.upload((lines + line).joinToString("\n", postfix = "\n").toByteArray())
        val tree = client.createTree(head.tree, mapOf(DELETED to blob))
        val message = "$device: deleted a save of ${path.substringAfterLast("/")} from the history\n"
        client.moveBranch(client.createCommit(message, tree, head.commit))
    }

    private fun deletedLines(head: GitHubClient.Head): List<String> =
        client.fileAt(DELETED, head.commit)
            ?.let { String(client.download(it)).lines().filter(String::isNotBlank) }
            .orEmpty()

    private fun deletedLine(
        path: String,
        commit: String,
    ) = "$commit $path"

    /**
     * A version put back after a conflict is there twice, and the newer mention is enough. Two
     * with the same date are only taken for one if they also hold the same.
     */
    private fun withoutRepeats(
        path: String,
        copies: List<SavedCopy>,
    ): List<SavedCopy> {
        val alike = copies.groupBy { it.copy(commit = "") }
        return copies.distinctBy { copy ->
            val key = copy.copy(commit = "")
            when {
                copy.device == null || alike.getValue(key).size == 1 -> copy.commit
                else -> key to client.fileAt(path, copy.commit)
            }
        }
    }

    /** Whether what is on this device is the newest version in the repo. */
    fun isCurrent(path: String): Boolean {
        val head = client.head() ?: return false
        return client.fileAt(path, head.commit) == shaOf(fileFor(path))
    }

    /**
     * Puts [path] back to how it was at [commit]. What is here now is sent first, so it can be
     * gone back to in turn; if it cannot be sent, nothing changes.
     *
     * @return whether the change has also reached the repo. If not, the next sync sends it.
     */
    fun restore(
        path: String,
        commit: String,
    ): Boolean {
        sync()
        val sha =
            client.fileAt(path, commit)
                ?: throw GitHubException(GitHubProblem.UNEXPECTED, "That version has no such file")
        val content = client.download(sha)
        stopIfAsked()
        replace(path, fileFor(path), content)

        return try {
            sync(restored = path)
            true
        } catch (e: GitHubException) {
            Timber.w(e, "GitHub sync: restored here, not sent yet")
            false
        }
    }

    private fun scan(): Map<String, LocalFile> =
        folders.flatMap { (name, folder) ->
            folder.walkTopDown()
                .filter { it.isFile && it.length() > 0 && !isTemporary(it.name) }
                .map { file -> "$name/${file.toRelativeString(folder).replace(File.separatorChar, '/')}" to file }
                .filter { (path, _) -> SlotFiles.mayBeSynced(path) }
                .map { (path, file) ->
                    val isTooBig = file.length() > LARGEST_FILE
                    if (isTooBig) Timber.w("GitHub sync: too big to send: %s", path)
                    val sha = if (isTooBig) "" else GitHash.ofBlob(file.readBytes())
                    path to LocalFile(file, sha, file.lastModified(), isTooBig)
                }
        }.toMap()

    /** Half-written files: ours, and the ones Android's `AtomicFile` leaves. */
    private fun isTemporary(name: String) = name.startsWith(".") || name.endsWith(".new") || name.endsWith(".bak")

    private fun isOurs(path: String): Boolean {
        val parts = path.split("/")
        return parts.size > 1 &&
            parts.first() in folders &&
            SlotFiles.mayBeSynced(path) &&
            parts.none { it.isEmpty() || it == "." || it == ".." || it.contains('\\') || it.contains('\u0000') } &&
            !isTemporary(parts.last())
    }

    private fun fileFor(path: String): File {
        require(isOurs(path)) { "Not a synced file" }
        return File(folders.getValue(path.substringBefore("/")), path.substringAfter("/"))
    }

    private fun shaOf(file: File): String? =
        file.takeIf { it.isFile && it.length() > 0 }?.let { GitHash.ofBlob(it.readBytes()) }

    private fun stopIfAsked() {
        if (shouldStop()) throw CancellationException("The sync was asked to stop")
    }

    companion object {
        private const val MAX_ROUNDS = 3

        /** One line for each version that Save history leaves out. */
        private const val DELETED = "deleted-saves.txt"
        private const val HISTORY_PAGE = 30
        private const val VERSIONS_TO_CHECK = 10

        /** GitHub takes about 40 MB at once, and sending makes a file a third bigger. */
        private const val LARGEST_FILE = 30L * 1024 * 1024

        /** Small enough that a first sync cut short keeps most of what it sent. */
        private const val FILES_PER_COMMIT = 40

        /** GitHub allows about 80 new files a minute, which only a first sync comes near. */
        private const val UPLOADS_BEFORE_PACING = 40
        private const val PACE_MILLIS = 800L

        private val STATES_README =
            """
            # RetroFork states

            The latest of each manual state, slots 1 to 4, with its picture. There is no history here:
            this branch is replaced at each sync. To delete a state, use Save history in RetroFork.
            A file deleted here comes back from the devices that have it.
            """.trimIndent() + "\n"

        private val README =
            """
            # RetroFork saves

            In-game saves and button layouts, kept here by [RetroFork](https://github.com/jarretmorton/RetroFork).

            - `saves/<system>/` holds in-game saves.
            - `configs/<system>/` holds each game's button layout and screen position.
            - `deleted-saves.txt` lists the saves you deleted in Save history. They are no longer
              shown there, but are still in this repo's own history.

            Every earlier version is in the history. To go back to one, hold the game in RetroFork's
            library and choose Save history. Deleting a file here does not delete it on a device,
            which will send it again.

            Manual states, slots 1 to 4, are on the branch whose name ends in `-states`. It holds the
            latest of each and no history.
            """.trimIndent() + "\n"
    }
}
