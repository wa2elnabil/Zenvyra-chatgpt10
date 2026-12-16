package com.zenvyra.app.ui.vm

import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.ProxyProtocol
import com.zenvyra.app.data.net.ProxyCandidateSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartConnectShortlistTest {
    private fun profile(
        id: String,
        protocol: ProxyProtocol,
        tcp: Long? = null,
        http: Long? = null,
        proxyTestedAt: Long? = null
    ) = ProxyProfile(
        id = id,
        subscriptionId = "sub",
        name = id,
        protocol = protocol,
        server = "$id.example",
        port = 443,
        rawLink = "${protocol.scheme}://placeholder@$id.example:443",
        lastTcpLatencyMs = tcp,
        lastHttpLatencyMs = http,
        lastProxyTestedAt = proxyTestedAt
    )

    @Test
    fun hysteria2ShortlistIsBoundedAndPrioritizesPreviousLeadersAndUntestedProfiles() {
        val candidates = (1..30).map {
            profile("hy$it", ProxyProtocol.HYSTERIA2, http = if (it == 25) 12 else null,
                proxyTestedAt = if (it <= 10) 1_000L + it else null)
        } + profile("vless", ProxyProtocol.VLESS, tcp = 10)
        val shortlist = ProxyCandidateSelector.buildShortlist(candidates)
        val hysteria = shortlist.filter { it.protocol == ProxyProtocol.HYSTERIA2 }
        assertEquals(12, hysteria.size)
        assertTrue(hysteria.any { it.id == "hy25" })
        assertTrue(hysteria.any { it.id == "hy11" })
        assertTrue(hysteria.none { it.id == "hy1" })
    }

    @Test
    fun shortlistIsFairAcrossTcpProtocolsAndRetainsPreviousLeaders() {
        val candidates = (1..12).map { profile("v$it", ProxyProtocol.VLESS, tcp = it.toLong()) } +
            (1..5).map { profile("t$it", ProxyProtocol.TROJAN, tcp = it.toLong()) } +
            (1..4).map { profile("s$it", ProxyProtocol.SHADOWSOCKS, tcp = it.toLong()) } +
            profile("vleader", ProxyProtocol.VLESS, http = 5)
        val shortlist = ProxyCandidateSelector.buildShortlist(candidates)
        assertTrue(shortlist.any { it.id == "vleader" })
        assertTrue(shortlist.count { it.protocol == ProxyProtocol.VLESS } >= 3)
        assertTrue(shortlist.count { it.protocol == ProxyProtocol.TROJAN } >= 3)
        assertTrue(shortlist.count { it.protocol == ProxyProtocol.SHADOWSOCKS } >= 3)
    }
}
