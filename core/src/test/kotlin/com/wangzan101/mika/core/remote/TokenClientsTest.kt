package com.wangzan101.mika.core.remote

import com.wangzan101.mika.core.mcp.FakeRemoteTasks
import com.wangzan101.mika.core.mcp.McpEndpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

/** 凭访问令牌连进来的 AI 都记下来:报的名字、经哪条路、什么时候用过;网页版 AI 的授权另有记录,不记在这。 */
class TokenClientsTest {
    private var now = 1_000L
    private var saved: String? = null
    private var saves = 0
    private fun store() = TokenClients(load = { saved }, save = { saved = it; saves++ }, clock = { now })

    private val clients = store()
    private val endpoints = RemoteEndpoints(FakeRemoteTasks(), "test", clock = { now }, protocol = McpEndpoint, tokenClients = clients)

    private fun mcp(body: String, source: String = "relay|203.0.113.5", ua: String? = null, owner: String = "owner-a",
                    client: RemoteOAuth.ClientRef? = null) =
        endpoints.handle(HttpRequest("POST", "/mcp", HEADERS + (ua?.let { mapOf("user-agent" to it) } ?: emptyMap()), body.toByteArray(),
            InetAddress.getByAddress(byteArrayOf(0, 0, 0, 0)), source = source).ownedBy(owner, client)).status

    private fun usb(body: String) = endpoints.handle(HttpRequest("POST", "/mcp", HEADERS, body.toByteArray(),
        InetAddress.getLoopbackAddress()).ownedBy(RemoteOwnership.USB)).status

    private fun cli(address: String) = endpoints.handle(HttpRequest("GET", "/api/v1", mapOf("x-mika-client" to "mika-cli/0.1.62"), ByteArray(0),
        InetAddress.getByName(address)).ownedBy("owner-a")).status

    private fun names() = clients.clients.value.map { it.name to it.via }

    @Test fun mcpClientIsListedByTheNameItReportsAndTheRoute() {
        assertEquals(200, mcp(init("claude-code")))
        assertEquals(listOf("claude-code" to RemoteTransport.Relay), names())
    }

    @Test fun laterCallsWithoutANameKeepTheEntryFresh() {
        mcp(init("claude-code"))
        now += 60_000
        mcp(PING)
        assertEquals(now, clients.clients.value.single().lastAt)
        assertEquals(1_000L, clients.clients.value.single().firstAt)
    }

    @Test fun twoAisFromOneAddressAreToldApartByUserAgent() {
        // 经 Tailscale 来的来源是对方公网地址,一台电脑上的两个 AI 地址一样
        mcp(init("claude-code"), ua = "claude-code/2")
        mcp(init("codex-mcp-client"), ua = "codex/1")
        now += 1
        mcp(PING, ua = "claude-code/2")
        assertEquals(listOf("claude-code", "codex-mcp-client"), clients.clients.value.map { it.name })
    }

    @Test fun commandLineAndUsbAreListedToo() {
        assertEquals(200, cli("192.168.1.20"))
        now += 1
        assertEquals(200, usb(init("claude-code")))
        assertEquals(listOf("claude-code" to RemoteTransport.Usb, "mika-cli" to RemoteTransport.Network), names())
    }

    @Test fun webAisSignedInWithACodeAreNotDoubleListed() {
        mcp(init("claude-ai"), client = RemoteOAuth.ClientRef("c1", "Claude"))
        assertTrue(clients.clients.value.isEmpty())
    }

    @Test fun unknownNamesAreNotRecorded() {
        // 手机重启后对方没再握手,这次不知道是谁:不记一条没名字的
        mcp(PING)
        assertTrue(clients.clients.value.isEmpty())
    }

    @Test fun listSurvivesRestartAndUseIsSavedAtMostEveryTenMinutes() {
        mcp(init("claude-code"))
        assertEquals(1, saves)
        now += 60_000; mcp(PING)
        assertEquals(1, saves)
        now += 10 * 60_000; mcp(PING)
        assertEquals(2, saves)
        assertEquals(listOf("claude-code" to RemoteTransport.Relay), store().clients.value.map { it.name to it.via })
    }

    @Test fun newTokenClearsAllButUsb() {
        mcp(init("claude-code"))
        usb(init("codex"))
        clients.clearShared()
        assertEquals(listOf("codex" to RemoteTransport.Usb), names())
        assertEquals(listOf("codex"), store().clients.value.map { it.name })
    }

    @Test fun versionIsDroppedFromReportedNames() {
        assertEquals("mika-cli", TokenClients.normalize("mika-cli/0.1.62"))
        assertEquals("", TokenClients.normalize(null))
    }

    private companion object {
        val HEADERS = mapOf("content-type" to "application/json")
        const val PING = """{"jsonrpc":"2.0","id":1,"method":"ping"}"""
        fun init(name: String) = """{"jsonrpc":"2.0","id":3,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"$name","version":"1"}}}"""
    }
}
