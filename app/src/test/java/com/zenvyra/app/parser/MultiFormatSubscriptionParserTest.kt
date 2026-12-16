package com.zenvyra.app.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiFormatSubscriptionParserTest {
    private val parser = SubscriptionParser()

    @Test
    fun sip008_json_parses_shadowsocks_servers() {
        val body = """
            {"version":1,"servers":[
              {"server":"1.2.3.4","server_port":8388,"method":"aes-256-gcm","password":"secret","remarks":"SIP008 Node"}
            ]}
        """.trimIndent()
        val result = parser.parse(body, "sub-sip")
        assertEquals(1, result.profiles.size)
        assertEquals("1.2.3.4", result.profiles[0].server)
        assertEquals(8388, result.profiles[0].port)
    }


    @Test
    fun duplicate_sip008_entries_are_collapsed_by_stable_profile_identity() {
        val body = """
            {"version":1,"servers":[
              {"server":"1.2.3.4","server_port":8388,"method":"aes-256-gcm","password":"secret","remarks":"Same node"},
              {"server":"1.2.3.4","server_port":8388,"method":"aes-256-gcm","password":"secret","remarks":"Same node"}
            ]}
        """.trimIndent()
        val result = parser.parse(body, "sub-sip-duplicates")
        assertEquals(1, result.profiles.size)
        assertEquals(1, result.skippedLines)
        assertEquals(0, result.profiles[0].sortOrder)
    }

    @Test
    fun clash_yaml_parses_ss_proxy() {
        val body = """
            proxies:
              - name: Clash SS
                type: ss
                server: 10.0.0.1
                port: 443
                cipher: aes-128-gcm
                password: pass
        """.trimIndent()
        val result = parser.parse(body, "sub-clash")
        assertEquals(1, result.profiles.size)
        assertEquals("10.0.0.1", result.profiles[0].server)
        assertTrue(result.profiles[0].rawLink.startsWith("ss://"))
    }

    @Test
    fun clash_yaml_brackets_ipv6_server_authority() {
        val body = """
            proxies:
              - name: IPv6 VLESS
                type: vless
                server: 2001:db8::1
                port: 443
                uuid: 11111111-1111-1111-1111-111111111111
                tls: true
                servername: example.com
        """.trimIndent()
        val result = parser.parse(body, "sub-ipv6")
        assertEquals(1, result.profiles.size)
        assertEquals("2001:db8::1", result.profiles[0].server)
        assertEquals(443, result.profiles[0].port)
    }


    @Test
    fun clash_yaml_detects_reality_and_preserves_skip_cert_verify() {
        val body = """
            proxies:
              - name: Reality node
                type: vless
                server: reality.example.com
                port: 443
                uuid: 11111111-1111-1111-1111-111111111111
                tls: true
                servername: www.example.com
                skip-cert-verify: true
                reality-opts:
                  public-key: public-key-value
                  short-id: 1234
        """.trimIndent()
        val result = parser.parse(body, "sub-reality")
        assertEquals(1, result.profiles.size)
        val profile = result.profiles[0]
        assertEquals("reality", profile.security)
        assertEquals("public-key-value", profile.publicKey)
        assertEquals("1234", profile.shortId)
        assertTrue(profile.allowInsecure)
    }

    @Test
    fun clash_yaml_respects_trojan_tls_false() {
        val body = """
            proxies:
              - name: Trojan without TLS
                type: trojan
                server: trojan.example.com
                port: 443
                password: secret
                tls: false
        """.trimIndent()
        val result = parser.parse(body, "sub-trojan-no-tls")
        assertEquals(1, result.profiles.size)
        assertEquals("none", result.profiles[0].security)
    }

    @Test
    fun clash_yaml_preserves_hysteria2_security_and_obfuscation_settings() {
        val body = """
            proxies:
              - name: HY2
                type: hysteria2
                server: hy.example.com
                port: 8443
                password: p@ss word
                sni: sni.example.com
                skip-cert-verify: true
                obfs: salamander
                obfs-password: hidden
                up: 100 Mbps
                down: 200 Mbps
                alpn: h3
                fingerprint: chrome
        """.trimIndent()
        val result = parser.parse(body, "sub-hy2")
        assertEquals(1, result.profiles.size)
        val profile = result.profiles[0]
        assertEquals("hy.example.com", profile.server)
        assertEquals(8443, profile.port)
        assertEquals("p@ss word", profile.password)
        assertEquals("sni.example.com", profile.sni)
        assertTrue(profile.allowInsecure)
        assertEquals("salamander", profile.obfs)
        assertEquals("hidden", profile.obfsPassword)
        assertEquals(100, profile.upMbps)
        assertEquals(200, profile.downMbps)
        assertEquals("h3", profile.alpn)
        assertEquals("chrome", profile.fingerprint)
    }


    @Test
    fun clash_yaml_encodes_proxy_credentials_and_parses_ipv6_authority() {
        val body = """
            proxies:
              - name: Authenticated SOCKS
                type: socks5
                server: 2001:db8::2
                port: 1080
                username: user@realm
                password: p:ss word
        """.trimIndent()
        val result = parser.parse(body, "sub-socks-ipv6")
        assertEquals(1, result.profiles.size)
        val profile = result.profiles[0]
        assertEquals("2001:db8::2", profile.server)
        assertEquals(1080, profile.port)
        assertEquals("user@realm", profile.username)
        assertEquals("p:ss word", profile.password)
    }


    @Test
    fun xray_vless_outbound_imports_all_servers_and_users() {
        val body = """
            {
              "protocol": "vless",
              "tag": "multi-node",
              "settings": {
                "vnext": [
                  {
                    "address": "one.example.com",
                    "port": 443,
                    "users": [
                      {"id": "11111111-1111-1111-1111-111111111111"},
                      {"id": "22222222-2222-2222-2222-222222222222"}
                    ]
                  },
                  {
                    "address": "two.example.com",
                    "port": 8443,
                    "users": [{"id": "33333333-3333-3333-3333-333333333333"}]
                  }
                ]
              },
              "streamSettings": {"network": "tcp", "security": "tls"}
            }
        """.trimIndent()
        val result = parser.parse(body, "sub-xray-multi")
        assertEquals(3, result.profiles.size)
        assertEquals(listOf("one.example.com", "one.example.com", "two.example.com"), result.profiles.map { it.server })
        assertEquals(listOf(0, 1, 2), result.profiles.map { it.sortOrder })
    }

    @Test
    fun xray_outbound_json_parses_vless() {
        val body = """
            {
              "protocol": "vless",
              "tag": "xray-vless",
              "settings": {
                "vnext": [{
                  "address": "example.com",
                  "port": 443,
                  "users": [{"id": "11111111-1111-1111-1111-111111111111", "encryption": "none"}]
                }]
              },
              "streamSettings": {"network": "tcp", "security": "tls", "tlsSettings": {"serverName": "example.com"}}
            }
        """.trimIndent()
        val result = parser.parse(body, "sub-xray")
        assertEquals(1, result.profiles.size)
        assertEquals("example.com", result.profiles[0].server)
        assertTrue(result.profiles[0].rawLink.startsWith("vless://"))
    }
}
