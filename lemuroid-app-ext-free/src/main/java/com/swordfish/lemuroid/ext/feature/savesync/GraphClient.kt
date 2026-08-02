package com.swordfish.lemuroid.ext.feature.savesync

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The slice of Microsoft Graph this project needs, over plain OkHttp. The Graph SDK is not worth
 * its weight for four operations.
 *
 * Remote layout mirrors the local tree exactly, under the drive root:
 * `/Emulation/{saves,states,configs}/<systemId>/<file>`.
 */
class GraphClient(
    private val httpClient: OkHttpClient,
    private val auth: TokenProvider,
    private val baseUrl: String = GRAPH_BASE_URL,
) {
    data class RemoteFile(
        /** Path relative to the synced folder, e.g. `snes/Super Mario World.srm`. */
        val relativePath: String,
        val size: Long,
        /** Epoch millis, taken from fileSystemInfo so it survives a round trip. */
        val lastModified: Long,
    )

    /**
     * Lists every file beneath [folderPath], recursing into subdirectories and following paging.
     *
     * Graph returns at most a page at a time and signals more with `@odata.nextLink`; ignoring
     * that silently truncates the listing, which would look like "remote file missing" and
     * trigger a spurious upload.
     */
    fun listFiles(folderPath: String): List<RemoteFile> {
        val results = mutableListOf<RemoteFile>()
        collectFiles(folderPath, "", results)
        return results
    }

    private fun collectFiles(
        folderPath: String,
        relativePrefix: String,
        into: MutableList<RemoteFile>,
    ) {
        var url: String? =
            "$baseUrl/me/drive/root:/${encodePath(folderPath)}:/children"
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("\$select", "name,size,folder,file,fileSystemInfo")
                .addQueryParameter("\$top", PAGE_SIZE.toString())
                .build()
                .toString()

        while (url != null) {
            val body = get(url) ?: return
            val json = JSONObject(body)
            val items = json.optJSONArray("value") ?: return

            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                val name = item.optString("name")
                val childRelative = if (relativePrefix.isEmpty()) name else "$relativePrefix/$name"

                if (item.has("folder")) {
                    collectFiles("$folderPath/$name", childRelative, into)
                    continue
                }

                into.add(
                    RemoteFile(
                        relativePath = childRelative,
                        size = item.optLong("size", 0L),
                        lastModified =
                            parseGraphTimestamp(
                                item.optJSONObject("fileSystemInfo")?.optString("lastModifiedDateTime"),
                            ),
                    ),
                )
            }

            url = json.optString("@odata.nextLink").takeIf { it.isNotBlank() }
        }
    }

    fun download(
        remotePath: String,
        destination: File,
    ) {
        destination.parentFile?.mkdirs()

        val request = authorized("$baseUrl/me/drive/root:/${encodePath(remotePath)}:/content").build()

        execute(request).use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Download of $remotePath failed: ${response.code}")
            }
            val stream = response.body?.byteStream() ?: throw IllegalStateException("Empty body")
            destination.outputStream().use { output -> stream.copyTo(output) }
        }
    }

    /**
     * Uploads [source] to [remotePath], then stamps the remote copy with the local mtime.
     *
     * That second step is not optional. Without it the remote timestamp is the moment of upload,
     * which is always newer than the local file — so the next sync would see a "remote update",
     * download it back, and the two sides would ping-pong forever.
     */
    fun upload(
        remotePath: String,
        source: File,
    ) {
        val chunked = source.length() >= SIMPLE_UPLOAD_LIMIT

        // Which branch ran is otherwise invisible, and the resumable path is the one that cannot
        // be exercised without a large file — so a test of it has no evidence to point at.
        Timber.i(
            "Uploading %s (%d bytes) via %s",
            remotePath,
            source.length(),
            if (chunked) "resumable upload session" else "simple PUT",
        )

        if (chunked) {
            resumableUpload(remotePath, source)
        } else {
            simpleUpload(remotePath, source)
        }
        setLastModified(remotePath, source.lastModified())
    }

    private fun simpleUpload(
        remotePath: String,
        source: File,
    ) {
        val request =
            authorized("$baseUrl/me/drive/root:/${encodePath(remotePath)}:/content")
                .put(source.asRequestBody())
                .build()

        execute(request).use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Upload of $remotePath failed: ${response.code}")
            }
        }
    }

    /**
     * Chunked upload for anything at or above Graph's 4 MB simple-upload ceiling. PSP and N64
     * save states routinely exceed it.
     */
    private fun resumableUpload(
        remotePath: String,
        source: File,
    ) {
        val sessionRequest =
            authorized("$baseUrl/me/drive/root:/${encodePath(remotePath)}:/createUploadSession")
                .post(
                    JSONObject()
                        .put(
                            "item",
                            JSONObject().put("@microsoft.graph.conflictBehavior", "replace"),
                        )
                        .toString()
                        .toRequestBody(JSON_MEDIA_TYPE),
                )
                .build()

        val uploadUrl =
            execute(sessionRequest).use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Upload session for $remotePath failed: ${response.code}")
                }
                JSONObject(response.body?.string().orEmpty()).getString("uploadUrl")
            }

        val total = source.length()
        var offset = 0L

        source.inputStream().buffered().use { input ->
            val buffer = ByteArray(CHUNK_SIZE)
            while (offset < total) {
                // Must fill the buffer, not take whatever one read() returns: Graph requires
                // every chunk except the last to be a multiple of 320 KiB, and a short read
                // mid-stream would silently violate that.
                val read = input.readFully(buffer)
                if (read <= 0) break

                val end = offset + read - 1
                // The upload URL is pre-authorised, so it deliberately carries no bearer token.
                val chunkRequest =
                    Request.Builder()
                        .url(uploadUrl)
                        .header("Content-Range", "bytes $offset-$end/$total")
                        .put(buffer.copyOf(read).toRequestBody(BINARY_MEDIA_TYPE))
                        .build()

                httpClient.newCall(chunkRequest).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException(
                            "Chunk $offset-$end of $remotePath failed: ${response.code}",
                        )
                    }
                }

                offset += read
            }
        }
    }

    /** Writes the local modification time onto the remote item. See [upload]. */
    fun setLastModified(
        remotePath: String,
        lastModified: Long,
    ) {
        val body =
            JSONObject()
                .put(
                    "fileSystemInfo",
                    JSONObject().put("lastModifiedDateTime", formatGraphTimestamp(lastModified)),
                )
                .toString()
                .toRequestBody(JSON_MEDIA_TYPE)

        val request =
            authorized("$baseUrl/me/drive/root:/${encodePath(remotePath)}")
                .patch(body)
                .build()

        execute(request).use { response ->
            if (!response.isSuccessful) {
                // Worth shouting about: the upload succeeded but the timestamp did not stick, so
                // the next sync will see a phantom remote change.
                Timber.w("Could not set remote timestamp on %s: %d", remotePath, response.code)
            }
        }
    }

    private fun get(url: String): String? {
        execute(authorized(url).build()).use { response ->
            if (response.code == HTTP_NOT_FOUND) {
                // A folder that does not exist yet simply has nothing in it.
                return null
            }
            if (!response.isSuccessful) {
                throw IllegalStateException("GET $url failed: ${response.code}")
            }
            return response.body?.string()
        }
    }

    private fun authorized(url: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${auth.accessToken()}")

    /**
     * Runs a request, and on a 401 refreshes the token once and retries.
     *
     * Access tokens last about an hour, so a long sync can outlive the token it started with.
     */
    private fun execute(request: Request): Response {
        val response = httpClient.newCall(request).execute()
        if (response.code != HTTP_UNAUTHORIZED) {
            return response
        }

        response.close()
        Timber.i("Access token rejected, refreshing and retrying once")

        val retried =
            request.newBuilder()
                .header("Authorization", "Bearer ${auth.accessToken(forceRefresh = true)}")
                .build()

        return httpClient.newCall(retried).execute()
    }

    private fun File.asRequestBody(): RequestBody = readBytes().toRequestBody(BINARY_MEDIA_TYPE)

    /** Reads until [buffer] is full or the stream ends. Returns the number of bytes read. */
    private fun InputStream.readFully(buffer: ByteArray): Int {
        var filled = 0
        while (filled < buffer.size) {
            val read = read(buffer, filled, buffer.size - filled)
            if (read < 0) break
            filled += read
        }
        return filled
    }

    companion object {
        const val GRAPH_BASE_URL = "https://graph.microsoft.com/v1.0"

        /** Graph refuses a simple PUT at or above 4 MB. */
        const val SIMPLE_UPLOAD_LIMIT = 4L * 1024L * 1024L

        /** Graph requires chunks to be a multiple of 320 KiB. */
        const val CHUNK_SIZE = 320 * 1024 * 10

        private const val PAGE_SIZE = 200
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_NOT_FOUND = 404

        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
        private val BINARY_MEDIA_TYPE = "application/octet-stream".toMediaType()

        /** Graph speaks ISO-8601 in UTC. */
        private fun graphDateFormat() =
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }

        fun formatGraphTimestamp(epochMillis: Long): String = graphDateFormat().format(Date(epochMillis))

        fun parseGraphTimestamp(value: String?): Long {
            if (value.isNullOrBlank()) return 0L
            // Graph may include fractional seconds; the format above does not, so trim them.
            val normalised = value.replace(Regex("\\.\\d+Z$"), "Z")
            return runCatching { graphDateFormat().parse(normalised)?.time ?: 0L }.getOrDefault(0L)
        }

        /** Path segments must be escaped individually — file names contain spaces and brackets. */
        fun encodePath(path: String): String =
            path.split("/")
                .filter { it.isNotEmpty() }
                .joinToString("/") { segment ->
                    java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
    }
}
