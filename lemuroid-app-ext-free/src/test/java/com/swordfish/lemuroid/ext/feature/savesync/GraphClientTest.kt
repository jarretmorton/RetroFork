package com.swordfish.lemuroid.ext.feature.savesync

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Exercises the Graph layer against a local server. Every one of these behaviours is invisible
 * until it goes wrong on a real account, and this project has no emulator smoke test — so they
 * are pinned here instead.
 */
class GraphClientTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var client: GraphClient
    private lateinit var auth: FakeAuth

    /** Hands out a new token each time, so a refresh is visible in the request headers. */
    private class FakeAuth : TokenProvider {
        var issued = 0
        var forcedRefreshes = 0

        override fun accessToken(forceRefresh: Boolean): String {
            if (forceRefresh) forcedRefreshes++
            if (forceRefresh || issued == 0) issued++
            return "token-$issued"
        }
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        auth = FakeAuth()
        client = GraphClient(OkHttpClient(), auth, baseUrl = server.url("/").toString().trimEnd('/'))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `timestamps round trip through the graph format`() {
        val millis = 1_700_000_000_000L
        val formatted = GraphClient.formatGraphTimestamp(millis)
        // Second precision: the sub-second part is deliberately dropped.
        assertEquals(millis / 1000 * 1000, GraphClient.parseGraphTimestamp(formatted))
    }

    @Test
    fun `fractional seconds from graph are parsed`() {
        val withFraction = "2023-11-14T22:13:20.1234567Z"
        assertEquals(
            GraphClient.parseGraphTimestamp("2023-11-14T22:13:20Z"),
            GraphClient.parseGraphTimestamp(withFraction),
        )
    }

    @Test
    fun `a malformed timestamp does not throw`() {
        assertEquals(0L, GraphClient.parseGraphTimestamp("not a date"))
        assertEquals(0L, GraphClient.parseGraphTimestamp(null))
        assertEquals(0L, GraphClient.parseGraphTimestamp(""))
    }

    @Test
    fun `path segments are escaped individually`() {
        assertEquals("Emulation/saves/snes", GraphClient.encodePath("Emulation/saves/snes"))
        // Spaces must become %20, not '+', and separators must survive.
        assertEquals(
            "Emulation/saves/snes/Super%20Mario%20World.srm",
            GraphClient.encodePath("Emulation/saves/snes/Super Mario World.srm"),
        )
    }

    @Test
    fun `a missing remote folder lists as empty rather than failing`() {
        server.enqueue(MockResponse().setResponseCode(404))
        assertTrue(client.listFiles("Emulation/saves").isEmpty())
    }

    @Test
    fun `listing follows paging`() {
        val page2Url = server.url("/page2").toString()

        server.enqueue(
            MockResponse().setBody(
                JSONObject()
                    .put("value", listOf(fileItem("a.srm", 10, "2023-11-14T22:13:20Z")).toJsonArray())
                    .put("@odata.nextLink", page2Url)
                    .toString(),
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                JSONObject()
                    .put("value", listOf(fileItem("b.srm", 20, "2023-11-14T22:13:21Z")).toJsonArray())
                    .toString(),
            ),
        )

        val files = client.listFiles("Emulation/saves")

        // Ignoring nextLink would silently truncate the listing, which looks like "remote file
        // missing" and causes a spurious re-upload.
        assertEquals(listOf("a.srm", "b.srm"), files.map { it.relativePath })
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `listing recurses into folders and builds relative paths`() {
        server.enqueue(
            MockResponse().setBody(
                JSONObject().put("value", listOf(folderItem("snes")).toJsonArray()).toString(),
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                JSONObject()
                    .put("value", listOf(fileItem("Mario.srm", 42, "2023-11-14T22:13:20Z")).toJsonArray())
                    .toString(),
            ),
        )

        val files = client.listFiles("Emulation/saves")

        assertEquals(listOf("snes/Mario.srm"), files.map { it.relativePath })
        assertEquals(42L, files.single().size)
    }

    @Test
    fun `a small file uses a single put and then stamps the timestamp`() {
        val source = temporaryFolder.newFile("small.srm")
        source.writeBytes(ByteArray(1024))
        source.setLastModified(1_700_000_000_000L)

        server.enqueue(MockResponse().setBody("{}"))
        server.enqueue(MockResponse().setBody("{}"))

        client.upload("Emulation/saves/snes/small.srm", source)

        val upload = server.takeRequest()
        assertEquals("PUT", upload.method)
        assertTrue(upload.path!!.endsWith(":/content"))

        // The timestamp PATCH is the whole reason sync converges. Without it the remote mtime is
        // the upload time, always newer than local, so every sync would re-download forever.
        val patch = server.takeRequest()
        assertEquals("PATCH", patch.method)
        val sent = JSONObject(patch.body.readUtf8())
        assertEquals(
            GraphClient.formatGraphTimestamp(source.lastModified()),
            sent.getJSONObject("fileSystemInfo").getString("lastModifiedDateTime"),
        )
    }

    @Test
    fun `a large file uses an upload session with content ranges`() {
        val size = (GraphClient.SIMPLE_UPLOAD_LIMIT + 1024).toInt()
        val source = temporaryFolder.newFile("big.state")
        source.writeBytes(ByteArray(size))
        source.setLastModified(1_700_000_000_000L)

        server.enqueue(
            MockResponse().setBody(
                JSONObject().put("uploadUrl", server.url("/upload-session").toString()).toString(),
            ),
        )
        repeat(chunkCountFor(size)) { server.enqueue(MockResponse().setBody("{}")) }
        server.enqueue(MockResponse().setBody("{}"))

        client.upload("Emulation/states/psp/big.state", source)

        val sessionRequest = server.takeRequest()
        assertEquals("POST", sessionRequest.method)
        assertTrue(sessionRequest.path!!.endsWith(":/createUploadSession"))

        var uploaded = 0L
        repeat(chunkCountFor(size)) {
            val chunk = server.takeRequest()
            assertEquals("PUT", chunk.method)
            val range = chunk.getHeader("Content-Range")
            assertNotNull("Every chunk must declare its range", range)
            assertTrue("Range must state the total size", range!!.endsWith("/$size"))
            uploaded += chunk.bodySize
        }
        assertEquals("Every byte must be sent exactly once", size.toLong(), uploaded)

        assertEquals("PATCH", server.takeRequest().method)
    }

    @Test
    fun `a 401 refreshes the token and retries once`() {
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(
            MockResponse().setBody(JSONObject().put("value", emptyList<String>().toJsonArray()).toString()),
        )

        client.listFiles("Emulation/saves")

        assertEquals(2, server.requestCount)
        val first = server.takeRequest()
        val retry = server.takeRequest()
        assertEquals("Bearer token-1", first.getHeader("Authorization"))
        // A long sync can outlive the token it started with, so the retry must carry a fresh one.
        assertEquals("Bearer token-2", retry.getHeader("Authorization"))
        assertTrue("The retry should force a refresh", auth.forcedRefreshes > 0)
    }

    @Test
    fun `download writes the body and creates parent directories`() {
        server.enqueue(MockResponse().setBody("save-data"))

        val destination = temporaryFolder.root.resolve("snes/nested/Mario.srm")
        client.download("Emulation/saves/snes/Mario.srm", destination)

        assertTrue(destination.exists())
        assertEquals("save-data", destination.readText())
    }

    private fun chunkCountFor(size: Int): Int =
        (size + GraphClient.CHUNK_SIZE - 1) / GraphClient.CHUNK_SIZE

    private fun fileItem(
        name: String,
        size: Long,
        modified: String,
    ) = JSONObject()
        .put("name", name)
        .put("size", size)
        .put("file", JSONObject())
        .put("fileSystemInfo", JSONObject().put("lastModifiedDateTime", modified))

    private fun folderItem(name: String) =
        JSONObject()
            .put("name", name)
            .put("folder", JSONObject().put("childCount", 1))

    private fun List<Any>.toJsonArray() = org.json.JSONArray(this)
}
