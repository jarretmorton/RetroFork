package com.swordfish.lemuroid.lib.savesync.github

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import okio.ByteString.Companion.decodeBase64

/** One repo, kept in memory, that answers as GitHub does for the calls the app makes. */
class PretendGitHub : Dispatcher() {
    class Commit(val sha: String, val message: String, val tree: String, val parent: String?)

    var isPrivate = true
    var validToken = "good-token"
    var canWrite = true
    var offline = false

    /** Answers this many more writes, then refuses with GitHub's rate limit. */
    var writesLeft = Int.MAX_VALUE

    /** Runs once, just before the next commit, and so before a branch moves: another device getting there first. */
    var beforeBranchMoves: (() -> Unit)? = null
    val requests = mutableListOf<String>()

    private val blobs = mutableMapOf<String, ByteArray>()
    private val trees = mutableMapOf<String, Map<String, String>>()
    private val commits = mutableMapOf<String, Commit>()
    private val heads = mutableMapOf<String, String>()
    private var head: String?
        get() = heads["main"]
        set(value) {
            heads["main"] = value!!
        }
    private var counter = 0

    fun file(
        path: String,
        branch: String = "main",
    ): String? =
        heads[branch]?.let {
            trees.getValue(commits.getValue(it).tree)[path]
        }?.let { String(blobs.getValue(it)) }

    fun paths(branch: String = "main"): Set<String> =
        heads[branch]?.let {
            trees.getValue(commits.getValue(it).tree).keys
        }.orEmpty()

    fun log(branch: String = "main"): List<Commit> =
        generateSequence(
            heads[branch]?.let {
                commits[it]
            },
        ) { commit -> commit.parent?.let { commits[it] } }.toList()

    /** A change made on github.com, or by another device. */
    fun commit(
        path: String,
        content: String?,
        message: String = "Update $path",
        branch: String = "main",
    ) {
        val files = heads[branch]?.let { trees.getValue(commits.getValue(it).tree) }.orEmpty().toMutableMap()
        if (content == null) files.remove(path) else files[path] = store(content.toByteArray())
        heads[branch] = addCommit(message, addTree(files), heads[branch])
    }

    @Synchronized
    override fun dispatch(request: RecordedRequest): MockResponse {
        val url = request.requestUrl!!
        val path = url.pathSegments.drop(3)
        requests += "${request.method} ${path.joinToString("/")}"

        if (offline) return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
        if (request.getHeader("Authorization") != "Bearer $validToken") return error(401, "Bad credentials")
        if (url.pathSegments.take(3) != listOf("repos", "me", "saves")) return error(404, "Not Found")

        val isWrite = request.method != "GET"
        if (isWrite && !canWrite) return error(403, "Resource not accessible by personal access token")
        if (isWrite && writesLeft-- <= 0) return error(403, "You have exceeded a secondary rate limit")
        val body = if (isWrite) Json.parseToJsonElement(request.body.readUtf8()).jsonObject else JsonObject(emptyMap())

        val isEmpty = head == null
        return when {
            path.isEmpty() ->
                json {
                    put("private", isPrivate)
                    put("full_name", "me/saves")
                    put("default_branch", "main")
                }
            path.take(2) == listOf("git", "ref") ->
                when {
                    isEmpty -> error(409, "Git Repository is empty.")
                    path[3] !in heads -> error(404, "Not Found")
                    else -> json { put("object", buildJsonObject { put("sha", heads.getValue(path[3])) }) }
                }
            path.first() == "contents" && isWrite -> {
                val sha = store(body.text("content").decodeBase64()!!.toByteArray())
                head = addCommit(body.text("message"), addTree(mapOf(path.drop(1).joinToString("/") to sha)), null)
                json { put("ok", true) }
            }
            path.first() == "contents" -> {
                val files = trees.getValue(commits.getValue(url.queryParameter("ref")!!).tree)
                val sha = files[path.drop(1).joinToString("/")] ?: return error(404, "Not Found")
                json { put("sha", sha) }
            }
            path.first() == "commits" ->
                listCommits(
                    url.queryParameter("sha")!!,
                    url.queryParameter("path")!!,
                    url.queryParameter("per_page")!!.toInt(),
                    url.queryParameter("page")!!.toInt(),
                )
            isEmpty -> error(409, "Git Repository is empty.")
            else -> gitData(path, isWrite, body)
        }
    }

    private fun gitData(
        path: List<String>,
        isWrite: Boolean,
        body: JsonObject,
    ): MockResponse =
        when (path[1]) {
            "blobs" ->
                if (isWrite) {
                    json { put("sha", store(body.text("content").decodeBase64()!!.toByteArray())) }
                } else {
                    MockResponse().setBody(Buffer().write(blobs.getValue(path[2])))
                }
            "trees" ->
                if (isWrite) {
                    val files = body.getValue("tree").jsonArray.map { it.jsonObject }
                    val (removed, kept) = files.partition { it["sha"] == JsonNull }
                    val added = kept.associate { it.text("path") to it.text("sha") }
                    val gone = removed.map { it.text("path") }.toSet()
                    val base = body["base_tree"]?.let { trees.getValue(it.jsonPrimitive.content) }.orEmpty()
                    require(added.values.all { it in blobs })
                    require(base.keys.containsAll(gone)) { "GitHub refuses to delete what is not there" }
                    require((base - gone + added).isNotEmpty()) { "GitHub refuses an empty tree" }
                    json { put("sha", addTree(base - gone + added)) }
                } else {
                    treeListing(trees.getValue(path[2]))
                }
            "commits" ->
                if (isWrite) {
                    beforeBranchMoves?.let {
                        beforeBranchMoves = null
                        it()
                    }
                    val parent = body.getValue("parents").jsonArray.singleOrNull()?.jsonPrimitive?.content
                    json { put("sha", addCommit(body.text("message"), body.text("tree"), parent)) }
                } else {
                    json {
                        put("tree", buildJsonObject { put("sha", commits.getValue(path[2]).tree) })
                        put("message", commits.getValue(path[2]).message)
                    }
                }
            "refs" -> if (path.size == 2) startBranch(body) else moveBranch(path[3], body)
            else -> error(404, "Not Found")
        }

    private fun startBranch(body: JsonObject): MockResponse {
        val branch = body.text("ref").removePrefix("refs/heads/")
        if (branch in heads) return error(422, "Reference already exists")
        heads[branch] = body.text("sha")
        return json { put("ok", true) }
    }

    private fun moveBranch(
        branch: String,
        body: JsonObject,
    ): MockResponse {
        val target = body.text("sha")
        if (body.getValue("force").jsonPrimitive.boolean) {
            require(branch != "main") { "Saves would lose their history" }
            heads[branch] = target
            return json { put("ok", true) }
        }
        val ancestors = generateSequence(commits.getValue(target)) { commit -> commit.parent?.let { commits[it] } }
        if (ancestors.none { it.sha == heads[branch] }) return error(422, "Update is not a fast forward")
        heads[branch] = target
        return json { put("ok", true) }
    }

    private fun treeListing(files: Map<String, String>): MockResponse =
        json {
            put("truncated", false)
            put(
                "tree",
                buildJsonArray {
                    files.keys.map { it.substringBeforeLast("/", "") }.filter { it.isNotEmpty() }.distinct().forEach {
                        add(
                            buildJsonObject {
                                put("path", it)
                                put("type", "tree")
                                put("sha", "0")
                            },
                        )
                    }
                    files.forEach { (path, sha) ->
                        add(
                            buildJsonObject {
                                put("path", path)
                                put("type", "blob")
                                put("sha", sha)
                                put("size", blobs.getValue(sha).size)
                            },
                        )
                    }
                },
            )
        }

    private fun listCommits(
        branch: String,
        path: String,
        perPage: Int,
        page: Int,
    ): MockResponse {
        val touching =
            log(branch).filter { commit ->
                val before = commit.parent?.let { trees.getValue(commits.getValue(it).tree)[path] }
                trees.getValue(commit.tree)[path] != before
            }
        val listed =
            buildJsonArray {
                touching.drop(perPage * (page - 1)).take(perPage).forEach {
                    add(
                        buildJsonObject {
                            put("sha", it.sha)
                            put(
                                "commit",
                                buildJsonObject {
                                    put("message", it.message)
                                    put("committer", buildJsonObject { put("date", "2026-12-01T00:00:00Z") })
                                },
                            )
                        },
                    )
                }
            }
        return MockResponse().setBody(listed.toString())
    }

    private fun store(content: ByteArray): String = GitHash.ofBlob(content).also { blobs[it] = content }

    private fun addTree(files: Map<String, String>): String = "tree${counter++}".also { trees[it] = files }

    private fun addCommit(
        message: String,
        tree: String,
        parent: String?,
    ): String = "commit${counter++}".also { commits[it] = Commit(it, message, tree, parent) }

    private fun json(build: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) =
        MockResponse().setBody(buildJsonObject(build).toString())

    private fun error(
        code: Int,
        message: String,
    ) = MockResponse().setResponseCode(code).setBody(JsonObject(mapOf("message" to JsonPrimitive(message))).toString())

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
}
