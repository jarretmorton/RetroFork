package com.swordfish.lemuroid.lib.savesync.github

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.ByteString.Companion.toByteString
import java.io.IOException

/** Which repo to use, and as whom. [toString] leaves the token out, so it cannot reach a log. */
class GitHubConnection(
    val owner: String,
    val repo: String,
    val branch: String,
    val token: String,
) {
    /** Where the states go: beside the saves, on a branch that keeps no history. */
    fun forStates() = GitHubConnection(owner, repo, branch + STATES_SUFFIX, token)

    val isForStates get() = branch.endsWith(STATES_SUFFIX)

    override fun toString() = "GitHubConnection"

    private companion object {
        const val STATES_SUFFIX = "-states"
    }
}

/**
 * The slice of GitHub's REST API that saves need, over plain OkHttp.
 *
 * Files are written through the Git Data API (blobs, a tree, a commit, then the branch), because
 * that puts many files in one commit. A branch with saves is never forced, so a sync that lost a
 * race finds out instead of erasing what the other device sent.
 */
class GitHubClient(
    private val httpClient: OkHttpClient,
    private val connection: GitHubConnection,
    private val baseUrl: HttpUrl = "https://api.github.com/".toHttpUrl(),
) {
    data class RepoInfo(val fullName: String, val defaultBranch: String)

    data class RemoteFile(val sha: String, val size: Long)

    data class Head(val commit: String, val tree: String, val message: String = "")

    data class Commit(val sha: String, val message: String, val date: String)

    /** Refuses a public repo here, before anything is read or written. */
    fun openRepo(): RepoInfo {
        val json = getJson(url()).jsonObject
        if (json["private"]?.jsonPrimitive?.booleanOrNull != true) {
            throw GitHubException(GitHubProblem.PUBLIC_REPO, "The repo is not private")
        }
        return RepoInfo(json.text("full_name"), json.text("default_branch"))
    }

    fun isOnBranch(name: String): Boolean = connection.branch == name

    /** Null when the repo has no commits at all. */
    fun head(): Head? {
        val commit =
            execute(request(url("git", "ref", "heads", connection.branch))).use { response ->
                when (response.code) {
                    HTTP_CONFLICT -> return null
                    HTTP_NOT_FOUND -> throw GitHubException(GitHubProblem.NO_BRANCH, "No such branch")
                }
                json(response).jsonObject.getValue("object").jsonObject.text("sha")
            }
        val json = getJson(url("git", "commits", commit)).jsonObject
        return Head(commit, json.getValue("tree").jsonObject.text("sha"), json.text("message"))
    }

    /** The same, but null as well while the branch does not exist. */
    fun headIfAny(): Head? =
        try {
            head()
        } catch (e: GitHubException) {
            if (e.problem == GitHubProblem.NO_BRANCH) null else throw e
        }

    /** The Git Data API cannot build on an empty repo; the contents API can start one. */
    fun startEmptyRepo(readme: String) {
        val body =
            buildJsonObject {
                put("message", "Start RetroFork saves")
                put("content", readme.toByteArray().toByteString().base64())
                put("branch", connection.branch)
            }
        json(execute(request(url("contents", "README.md")).put(body.toBody())))
    }

    /** Every file in [tree], by path. */
    fun files(tree: String): Map<String, RemoteFile> {
        val url = url("git", "trees", tree).newBuilder().addQueryParameter("recursive", "1").build()
        val json = getJson(url).jsonObject
        if (json["truncated"]?.jsonPrimitive?.booleanOrNull == true) {
            // Files left out of the listing would look like files that are not there.
            throw GitHubException(GitHubProblem.UNEXPECTED, "The repo has too many files to list")
        }
        return json.getValue("tree").jsonArray
            .map { it.jsonObject }
            .filter { it.text("type") == "blob" }
            .associate { it.text("path") to RemoteFile(it.text("sha"), it["size"]?.jsonPrimitive?.longOrNull ?: 0L) }
    }

    /** Checked against [sha], which is computed from the content, so a cut-off download is caught. */
    fun download(sha: String): ByteArray {
        val request = request(url("git", "blobs", sha)).header("Accept", RAW_MEDIA_TYPE)
        val bytes =
            execute(request).use { response ->
                requireSuccess(response)
                try {
                    response.body?.bytes() ?: ByteArray(0)
                } catch (e: IOException) {
                    throw GitHubException(GitHubProblem.OFFLINE, "The download was cut off", e)
                }
            }
        if (GitHash.ofBlob(bytes) != sha) {
            throw GitHubException(GitHubProblem.UNEXPECTED, "The download does not match its hash")
        }
        return bytes
    }

    /** Encoded while it is sent: a state may be 30 MB, which as one text would not fit in memory. */
    fun upload(content: ByteArray): String =
        json(execute(request(url("git", "blobs")).post(BlobBody(content)))).jsonObject.text("sha")

    private class BlobBody(private val content: ByteArray) : RequestBody() {
        override fun contentType() = "application/json".toMediaType()

        override fun writeTo(sink: BufferedSink) {
            sink.writeUtf8("{\"encoding\":\"base64\",\"content\":\"")
            for (start in content.indices step CHUNK_BYTES) {
                val size = minOf(CHUNK_BYTES, content.size - start)
                sink.writeUtf8(content.toByteString(start, size).base64())
            }
            sink.writeUtf8("\"}")
        }

        private companion object {
            /** A multiple of three, so that the pieces join up into one valid text. */
            const val CHUNK_BYTES = 3 * 16 * 1024
        }
    }

    /**
     * A tree like [base], or an empty one, with [files] (path to blob) added or replaced. Those
     * without a blob are taken out, and have to be in [base]. No other file is ever removed.
     */
    fun createTree(
        base: String?,
        files: Map<String, String?>,
    ): String =
        post(url("git", "trees")) {
            base?.let { put("base_tree", it) }
            put(
                "tree",
                buildJsonArray {
                    files.forEach { (path, sha) ->
                        add(
                            buildJsonObject {
                                put("path", path)
                                put("mode", "100644")
                                put("type", "blob")
                                put("sha", sha)
                            },
                        )
                    }
                },
            )
        }.text("sha")

    fun createCommit(
        message: String,
        tree: String,
        parent: String?,
    ): String =
        post(url("git", "commits")) {
            put("message", message)
            put("tree", tree)
            put("parents", buildJsonArray { parent?.let { add(JsonPrimitive(it)) } })
        }.text("sha")

    /** Moves the branch to [commit], or throws BRANCH_MOVED if it is no longer where we left it. */
    fun moveBranch(commit: String) {
        val body =
            buildJsonObject {
                put("sha", commit)
                put("force", false)
            }
        execute(request(url("git", "refs", "heads", connection.branch)).patch(body.toBody())).use { response ->
            if (response.code == HTTP_UNPROCESSABLE || response.code == HTTP_CONFLICT) {
                throw GitHubException(GitHubProblem.BRANCH_MOVED, "The branch moved during the sync")
            }
            requireSuccess(response)
        }
    }

    /**
     * Points the states' branch at [commit], which has no parent, so what was there before is gone.
     * GitHub cannot be asked to do this only if nothing changed, so it is looked at just before.
     *
     * @param expected where it was left, or null if there was no such branch.
     */
    fun replaceBranch(
        commit: String,
        expected: Head?,
    ) {
        check(connection.isForStates) { "Only the states have no history to lose" }
        if (headIfAny()?.commit != expected?.commit) {
            throw GitHubException(GitHubProblem.BRANCH_MOVED, "The branch moved during the sync")
        }
        val request =
            if (expected == null) {
                val body =
                    buildJsonObject {
                        put("ref", "refs/heads/${connection.branch}")
                        put("sha", commit)
                    }
                request(url("git", "refs")).post(body.toBody())
            } else {
                val body =
                    buildJsonObject {
                        put("sha", commit)
                        put("force", true)
                    }
                request(url("git", "refs", "heads", connection.branch)).patch(body.toBody())
            }
        execute(request).use { requireSuccess(it) }
    }

    /** The commits that changed [path], newest first. */
    fun commits(
        path: String,
        perPage: Int,
        page: Int = 1,
    ): List<Commit> {
        val url =
            url("commits").newBuilder()
                .addQueryParameter("sha", connection.branch)
                .addQueryParameter("path", path)
                .addQueryParameter("per_page", perPage.toString())
                .addQueryParameter("page", page.toString())
                .build()
        return getJson(url).jsonArray.map { it.jsonObject }.map {
            val commit = it.getValue("commit").jsonObject
            Commit(it.text("sha"), commit.text("message"), commit.getValue("committer").jsonObject.text("date"))
        }
    }

    /** The blob [path] was at [commit], or null if it was not there. */
    fun fileAt(
        path: String,
        commit: String,
    ): String? {
        val url =
            url("contents", *path.split("/").toTypedArray()).newBuilder()
                .addQueryParameter("ref", commit)
                .build()
        return execute(request(url)).use { response ->
            if (response.code == HTTP_NOT_FOUND) null else json(response).jsonObject.text("sha")
        }
    }

    private fun url(vararg segments: String): HttpUrl {
        val builder =
            baseUrl.newBuilder()
                .addPathSegment("repos")
                .addPathSegment(connection.owner)
                .addPathSegment(connection.repo)
        // Branch names may hold slashes, which belong in the path as they are.
        segments.forEach { builder.addPathSegments(it) }
        return builder.build()
    }

    private fun request(url: HttpUrl): Request.Builder =
        Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${connection.token}")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")

    private fun getJson(url: HttpUrl): JsonElement = json(execute(request(url)))

    private fun post(
        url: HttpUrl,
        body: JsonObjectBuilder.() -> Unit,
    ): JsonObject = json(execute(request(url).post(buildJsonObject(body).toBody()))).jsonObject

    private fun execute(request: Request.Builder): Response =
        try {
            httpClient.newCall(request.build()).execute()
        } catch (e: IOException) {
            throw GitHubException(GitHubProblem.OFFLINE, "Could not reach GitHub", e)
        }

    private fun json(response: Response): JsonElement =
        response.use {
            requireSuccess(it)
            val text =
                try {
                    it.body?.string().orEmpty()
                } catch (e: IOException) {
                    throw GitHubException(GitHubProblem.OFFLINE, "The answer was cut off", e)
                }
            try {
                Json.parseToJsonElement(text)
            } catch (e: IllegalArgumentException) {
                throw GitHubException(GitHubProblem.UNEXPECTED, "The answer was not JSON", e)
            }
        }

    private fun requireSuccess(response: Response) {
        if (response.isSuccessful) return

        val problem =
            when (response.code) {
                HTTP_UNAUTHORIZED -> GitHubProblem.BAD_TOKEN
                HTTP_NOT_FOUND -> GitHubProblem.NO_REPO
                HTTP_TOO_MANY -> GitHubProblem.RATE_LIMITED
                HTTP_FORBIDDEN ->
                    if (isRateLimit(
                            response,
                        )
                    ) {
                        GitHubProblem.RATE_LIMITED
                    } else {
                        GitHubProblem.READ_ONLY_TOKEN
                    }
                in SERVER_ERRORS -> GitHubProblem.OFFLINE
                else -> GitHubProblem.UNEXPECTED
            }
        throw GitHubException(problem, "GitHub answered ${response.code} to a ${response.request.method}")
    }

    /** GitHub answers 403 both to a token without permission and to too many requests. */
    private fun isRateLimit(response: Response): Boolean =
        response.header("retry-after") != null ||
            response.header("x-ratelimit-remaining") == "0" ||
            runCatching { response.peekBody(PEEK_BYTES).string() }.getOrDefault("").contains("rate limit", true)

    private fun JsonObject.toBody() = toString().toRequestBody("application/json".toMediaType())

    private fun JsonObject.text(key: String): String =
        this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull
            ?: throw GitHubException(GitHubProblem.UNEXPECTED, "The answer has no $key")

    companion object {
        private const val RAW_MEDIA_TYPE = "application/vnd.github.raw+json"
        private const val PEEK_BYTES = 4096L
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_CONFLICT = 409
        private const val HTTP_UNPROCESSABLE = 422
        private const val HTTP_TOO_MANY = 429
        private val SERVER_ERRORS = 500..599
    }
}
