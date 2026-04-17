package com.videodownloader.repository

import com.videodownloader.model.DownloadItem
import com.videodownloader.model.DownloadState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class JvmDownloadRepositoryTest {

    private lateinit var tempDir: File

    @BeforeTest
    fun setUp() {
        tempDir = Files.createTempDirectory("vd-test").toFile()
    }

    @AfterTest
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun progressiveDownload_completes_andWritesFullPayload() = runTest {
        val payload = ByteArray(256) { (it and 0xFF).toByte() }
        val repo = newRepo(okClient(payload))

        repo.startProgressiveDownload(DownloadItem(id = "v1", url = "http://x/1.mp4", title = "t"))
        advanceUntilTerminal(repo, "v1")

        val file = File(tempDir, "v1.mp4")
        assertTrue(file.exists(), "download file should exist")
        assertEquals(payload.size.toLong(), file.length())
        assertContentEquals(payload, file.readBytes())
        assertEquals(DownloadState.COMPLETED, repo.getDownloadFlow("v1").first()?.state)
    }

    @Test
    fun resumeDownload_sendsRangeHeader_andAppendsToExistingFile() = runTest {
        val fullPayload = ByteArray(400) { (it and 0xFF).toByte() }
        val resumeFrom = 150L
        File(tempDir, "v2.mp4").writeBytes(fullPayload.copyOfRange(0, resumeFrom.toInt()))

        val capturedRangeHeaders = mutableListOf<String?>()
        val client = HttpClient(MockEngine { request ->
            val range = request.headers["Range"]
            capturedRangeHeaders += range
            if (range != null) {
                val start = range.removePrefix("bytes=").substringBefore("-").toLong()
                val slice = fullPayload.copyOfRange(start.toInt(), fullPayload.size)
                respond(
                    content = slice,
                    status = HttpStatusCode.PartialContent,
                    headers = headersOf(
                        "Content-Length" to listOf(slice.size.toString()),
                        "Content-Range" to listOf("bytes $start-${fullPayload.size - 1}/${fullPayload.size}"),
                    ),
                )
            } else {
                respond(fullPayload, HttpStatusCode.OK, headersOf("Content-Length", fullPayload.size.toString()))
            }
        })
        val repo = newRepo(client)

        repo.startProgressiveDownload(DownloadItem(id = "v2", url = "http://x/2.mp4", title = "t"))
        advanceUntilTerminal(repo, "v2")

        assertEquals("bytes=$resumeFrom-", capturedRangeHeaders.singleOrNull())
        val file = File(tempDir, "v2.mp4")
        assertEquals(fullPayload.size.toLong(), file.length())
        assertContentEquals(fullPayload, file.readBytes())
    }

    @Test
    fun removeDownload_deletesFile_andClearsFlow() = runTest {
        val payload = ByteArray(64) { it.toByte() }
        val repo = newRepo(okClient(payload))
        val id = "v3"
        repo.startProgressiveDownload(DownloadItem(id = id, url = "http://x/3.mp4", title = "t"))
        advanceUntilTerminal(repo, id)

        assertTrue(File(tempDir, "$id.mp4").exists())

        repo.removeDownload(id)
        testScheduler.advanceUntilIdle()

        assertFalse(File(tempDir, "$id.mp4").exists(), "file should be deleted")
        assertNull(repo.getDownloadFlow(id).first())
    }

    @Test
    fun resumeDownload_whenNotPaused_doesNothing() = runTest {
        val repo = newRepo(okClient(ByteArray(8)))
        // No state for v4 at all
        repo.resumeDownload("v4")
        testScheduler.advanceUntilIdle()
        assertNull(repo.getDownloadFlow("v4").first())
    }

    @Test
    fun isDownloaded_trueWhenFileExists() = runTest {
        File(tempDir, "v5.mp4").writeBytes(ByteArray(32))
        val repo = newRepo(okClient(ByteArray(0)))
        assertTrue(repo.isDownloaded("v5"))
        assertFalse(repo.isDownloaded("missing"))
    }

    @Test
    fun getStorageStats_aggregatesFilesInDirectory() = runTest {
        File(tempDir, "small.mp4").writeBytes(ByteArray(1_000))
        val big = File(tempDir, "big.mp4").apply { writeBytes(ByteArray(50_000)) }
        big.setLastModified(1_000_000L) // oldest
        val repo = newRepo(okClient(ByteArray(0)))

        val stats = repo.getStorageStats()
        testScheduler.advanceUntilIdle()

        assertEquals(2, stats.totalDownloads)
        assertEquals(51_000L, stats.totalBytes)
        assertEquals("big", stats.largestDownloads.first().videoId)
        assertEquals("big", stats.oldestDownloads.first().videoId)
    }

    @Test
    fun enforceStorageLimit_removesOldestUntilUnderLimit() = runTest {
        File(tempDir, "old.mp4").apply { writeBytes(ByteArray(40_000)); setLastModified(1_000L) }
        File(tempDir, "new.mp4").apply { writeBytes(ByteArray(40_000)); setLastModified(9_000_000L) }
        val repo = newRepo(okClient(ByteArray(0)))

        repo.enforceStorageLimit(maxBytes = 50_000L)
        testScheduler.advanceUntilIdle()

        assertFalse(File(tempDir, "old.mp4").exists(), "oldest should be removed")
        assertTrue(File(tempDir, "new.mp4").exists(), "newer file should stay")
    }

    // ---------- helpers ----------

    private fun TestScope.newRepo(client: HttpClient): JvmDownloadRepository =
        JvmDownloadRepository(
            downloadDir = tempDir,
            client = client,
            scope = CoroutineScope(coroutineContext + Job()),
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

    private fun okClient(payload: ByteArray): HttpClient = HttpClient(MockEngine {
        respond(payload, HttpStatusCode.OK, headersOf("Content-Length", payload.size.toString()))
    })

    private suspend fun TestScope.advanceUntilTerminal(repo: JvmDownloadRepository, videoId: String) {
        repeat(200) {
            testScheduler.advanceUntilIdle()
            val state = repo.getDownloadFlow(videoId).first()?.state
            if (state == DownloadState.COMPLETED || state == DownloadState.FAILED) return
            yield()
        }
        error("download did not complete; last state = ${repo.getDownloadFlow(videoId).first()?.state}")
    }
}
