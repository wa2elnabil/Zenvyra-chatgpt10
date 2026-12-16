# Stage 6 — Server Parsing and Subscription Audit

## Scope

Reviewed the share-link parser, subscription body parser, SIP008 conversion, Xray outbound JSON conversion, the limited Clash/Mihomo YAML conversion, profile identity, and subscription redirect handling.

## Changes made

### 1. URI component encoding

`TextCodec.percentEncode()` previously tested each UTF-8 byte after converting it to a Unicode `Char`. Some non-ASCII bytes therefore passed `isLetterOrDigit()` and were emitted as literal characters instead of percent-encoded bytes.

The encoder now preserves only the ASCII URI-unreserved set (`A-Z`, `a-z`, `0-9`, `-._~`) and percent-encodes every other UTF-8 byte. Added tests cover non-ASCII text and reserved characters.

### 2. Redirect credential boundary

Subscription redirects previously treated a redirect as same-origin whenever the hostname stayed the same. Scheme and port changes were ignored, so custom headers could be forwarded to a different origin on the same hostname.

Origin comparison now includes scheme, hostname, and effective port. Sensitive and custom headers are stripped whenever any of those components changes. HTTPS-to-HTTP downgrade blocking remains unchanged.

### 3. IPv6 and credential-safe Clash conversion

Generated share links now bracket IPv6 literals in URI authorities. This applies to generated Shadowsocks, Trojan, VLESS, Hysteria2, SOCKS, HTTP, and WireGuard links. VMess stores the address in JSON and does not use a URI authority.

Clash SOCKS and HTTP usernames/passwords are now percent-encoded before building the intermediate share link, preserving values containing `@`, `:`, spaces, or other reserved characters.

### 4. Clash security and Hysteria2 settings

- VLESS Reality is detected from the flattened `reality-opts` public-key/short-id fields.
- `tls: false` is no longer converted into the literal security value `false`; it maps to `none`.
- Trojan `tls: false` is preserved as `security=none`.
- `skip-cert-verify` is carried into the generated VLESS, Trojan, and VMess representations.
- Clash Hysteria2 conversion now preserves SNI, insecure mode, obfuscation type/password, bandwidth limits, ALPN, and fingerprint.
- VLESS `insecure=1` and `allowInsecure=yes/on/true/1` are interpreted consistently by the share-link parser.

### 5. Xray JSON multi-entry conversion

The previous converter read only the first `servers` entry for Shadowsocks/Trojan and only the first `vnext` server and first user for VLESS/VMess. It now emits profiles for every valid server/user entry and counts malformed entries as skipped. A regression test covers multiple VLESS servers and users.

### 6. Duplicate multi-format entries

Multi-format results now pass through the same stable-ID deduplication principle used for newline share-link lists. Duplicate entries are removed, counted in `skippedLines`, and the remaining profiles receive contiguous sort orders.

## Files changed

- `app/src/main/java/com/zenvyra/app/util/TextCodec.kt`
- `app/src/main/java/com/zenvyra/app/data/net/SubscriptionFetcher.kt`
- `app/src/main/java/com/zenvyra/app/data/net/SubscriptionRedirectPolicy.kt`
- `app/src/main/java/com/zenvyra/app/parser/ShareLinkParser.kt`
- `app/src/main/java/com/zenvyra/app/parser/SubscriptionParser.kt`
- `app/src/main/java/com/zenvyra/app/parser/MultiFormatSubscriptionParser.kt`
- `app/src/test/java/com/zenvyra/app/util/TextCodecTest.kt` (new)
- `app/src/test/java/com/zenvyra/app/data/net/SubscriptionRedirectPolicyTest.kt`
- `app/src/test/java/com/zenvyra/app/parser/ShareLinkParserTest.kt`
- `app/src/test/java/com/zenvyra/app/parser/MultiFormatSubscriptionParserTest.kt`

## Remaining limitations

- The Clash/Mihomo parser is intentionally a small hand-written subset parser, not a complete YAML implementation. YAML anchors, aliases, arbitrary nested structures, complex flow collections, and all provider-specific extensions are not guaranteed to import correctly.
- Xray JSON import supports the implemented Shadowsocks, Trojan, VLESS, and VMess shapes. Hysteria/Hysteria2 JSON outbounds are not implemented by this importer.
- SIP008 import handles Shadowsocks entries; it is not a general-purpose parser for arbitrary JSON subscription formats.
- Share-link parsing and intermediate conversions do not prove that a server is reachable or that the native core accepts every imported option.

## Verification

- Standalone Kotlin smoke tests passed for `TextCodec.percentEncode/percentDecode` and redirect-origin policy.
- Kotlin compiler reported no syntax diagnostics for the changed parser, repository, networking, and codec source files. Full type resolution was unavailable because the project dependencies are not installed in this environment.
- Shell syntax checks passed.
- All project XML files parsed successfully.
- Both GitHub Actions workflow YAML files parsed successfully.
- The full Gradle unit-test task and Android build were not run: the Gradle distribution and Android SDK remain unavailable in this environment. The new JUnit regression tests are included but are **not claimed as executed**.
