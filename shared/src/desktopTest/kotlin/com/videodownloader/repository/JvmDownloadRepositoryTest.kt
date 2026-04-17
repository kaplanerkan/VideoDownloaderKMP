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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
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
        val client = HttpClient(MockEngine { _ ->
            respond(
                content = payload,
                status = HttpStatusCode.OK,
                headers = headersOf("Content-Length", payload.size.toString()),
            )
        })
        val repo = JvmDownloadRepository(
            downloadDir = tempDir,
            client = client,
            scope = CoroutineScope(coroutineContext + Job()),
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        repo.startProgressiveDownload(DownloadItem(id = "v1", url = "http://x/1.mp4", title = "t"))
        advanceUntilCompleted(repo, "v1")

        val file = File(tempDir, "v1.mp4")
        assertTrue(file.exists(), "download file should exist")
        assertEquals(payload.size.toLong(), file.length(), "file length")
        assertContentEquals(payload, file.readBytes(), "file bytes")
        assertEquals(DownloadState.COMPLETED, repo.getDownloadFlow("v1").first()?.state)
    }

    @Test
    fun resumeDownload_sendsRangeHeader_andAppendsToExistingFile() = runTest {
        val fullPayload = ByteArray(400) { (it and 0xFF).toByte() }
        val resumeFrom = 150L
        // Simulate a previously-paused partial file
        val file = File(tempDir, "v2.mp4").apply {
            writeBytes(fullPayload.copyOfRange(0, resumeFrom.toInt()))
        }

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
        val repo = JvmDownloadRepository(
            downloadDir = tempDir,
            client = client,
            scope = CoroutineScope(coroutineContext + Job()),
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )

        repo.startProgressiveDownload(DownloadItem(id = "v2", url = "http://x/2.mp4", title = "t"))
        advanceUntilCompleted(repo, "v2")

        assertEquals("bytes=$resumeFrom-", capturedRangeHeaders.singleOrNull(),
            "first (and only) request should carry Range header matching existing partial file")
        assertEquals(fullPayload.size.toLong(), file.length())
        assertContentEquals(fullPayload, file.readBytes())
    }

    private suspend fun TestScope.advanceUntilCompleted(repo: JvmDownloadRepository, videoId: String) {
        repeat(200) {
            testScheduler.advanceUntilIdle()
            val state = repo.getDownloadFlow(videoId).first()?.state
            if (state == DownloadState.COMPLETED || state == DownloadState.FAILED) return
            yield()
        }
        error("download did not complete; last state = ${repo.getDownloadFlow(videoId).first()?.state}")
    }
}
