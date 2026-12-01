package com.wangzan101.mika.core.model

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 只截一直没动静的调用：每发一个请求、收到回复、流里来一行都算进展。 */
class ModelProgressTest {
    @Test fun aCallThatNeverMovesEndsAfterTheQuietTime() = runTest {
        val started = currentTime
        assertNull(untilQuiet(150_000L) { CompletableDeferred<String>().await() })
        assertEquals(150_000L, currentTime - started)
    }

    @Test fun aCallThatKeepsMovingIsWaitedFor() = runTest {
        val reply = untilQuiet(150_000L) {
            repeat(10) { delay(100_000L); currentCoroutineContext()[ModelProgress]?.tick() }
            "好"
        }
        assertEquals("好", reply)
        assertEquals(1_000_000L, currentTime)
    }

    @Test fun aCallThatAnswersInTimeIsUntouched() = runTest {
        assertEquals("好", untilQuiet(150_000L) { delay(149_000L); "好" })
    }

    /** 适配器的请求经 HttpSupport：发请求、收到回复都记进展（流式时每一行也记）。 */
    @Test fun httpRequestsCountAsProgress() = runBlocking {
        MockWebServer().use { server ->
            val body = buildJsonObject {
                putJsonArray("choices") { add(buildJsonObject { put("finish_reason", "stop"); putJsonObject("message") { put("content", "好") } }) }
            }.toString()
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(body))
            server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream")
                .setBody("data: {\"choices\":[{\"delta\":{\"content\":\"好\"}}]}\n\ndata: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n"))
            server.start()
            val model = OpenAiCompatModel(server.url("/v1").toString().trimEnd('/'), "k", "m",
                Capabilities(true, false, 32000, false), OkHttpClient())
            val user = listOf(Message(Role.User, listOf(Part.Text("hi")), Author.User))
            val progress = ModelProgress()
            withContext(progress) { model.complete("s", user, emptyList()) }
            assertEquals(2L, progress.ticks)
            withContext(progress) { model.completeStreaming("s", user, emptyList()) {} }
            assertTrue("${progress.ticks}", progress.ticks >= 2L + 2 + 3)
        }
    }
}
