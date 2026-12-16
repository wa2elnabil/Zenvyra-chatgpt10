# Stage 7 — Smart Connect and server selection audit

## Scope
Reviewed `SmartConnectHelper`, `ProxyCandidateSelector`, `ProxyTester`, `AppViewModel.smartConnect/connectHome`, `LastConnect`, and the VPN service's network-recheck and health-failover paths.

## Confirmed behavior retained
- Home country filtering is applied before Smart Connect candidate testing.
- TCP latency is used for screening, not as proof that a proxy works.
- Final Smart Connect ranking uses successful `generate_204` responses through the proxy protocol.
- Hysteria2 is not TCP-screened because it uses QUIC/UDP.
- Manual selection disables Smart Connect and stores a single pinned candidate.
- Smart Connect saves only successfully response-tested candidates for initial connection fallback.

## Defects fixed

### 1. Unverified failover fallback
`ProxyVpnService.attemptFailover()` previously used `ranked.ifEmpty { pool }`. If every real proxy response test failed, the service still attempted TCP-reachable (or otherwise unverified) candidates. This could replace the current connection with a server that had not demonstrated working proxy traffic.

**Fix:** failover now attempts only candidates with successful proxy response measurements. If none pass, it retains the current tunnel, publishes a recoverable warning, and returns without selecting an unverified server.

### 2. Hysteria2 shortlist was unbounded
The shared shortlist included every Hysteria2 profile. Since TCP cannot pre-screen UDP/QUIC, a large Hysteria2 subscription could make Smart Connect and network rechecks test an arbitrarily large number of profiles.

**Fix:** cap Hysteria2 at 12 candidates per shortlist. Retain up to two previous successful proxy leaders, then fill remaining slots with never-tested or least-recently-tested profiles. This maintains protocol coverage without allowing Hysteria2 catalogue size to dominate test time.

### 3. Health monitoring stopped after an unsuccessful failover attempt
After three failed health probes, the monitor launched failover and exited. If there was no alternate candidate or no alternate passed proxy testing, no successful reconnect would start a replacement monitor. The active tunnel could therefore remain without subsequent health checks.

**Fix:** the monitor now waits for the failover job and resumes periodic checks if the same connection remains active. A successful reconnect replaces the monitor through the existing `startHealthMonitor()` path.

## Regression test changes
Updated `SmartConnectShortlistTest` to verify:
- Hysteria2 candidate count is bounded at 12.
- A previous successful Hysteria2 leader is retained.
- Never-tested Hysteria2 candidates are preferred over recently tested non-leaders.
- Existing TCP-protocol balancing and previous-leader retention remain covered.

## Verification status
- Source-level review of changed paths completed.
- Android manifest XML parsed successfully.
- GitHub Actions workflow YAML parsed successfully.
- `bash -n gradlew scripts/*.sh` passed.
- Full Gradle compilation and JUnit execution were not possible in this environment because the Android SDK is not configured and the Gradle distribution cannot be downloaded. Device-level latency, reconnect, and failover behavior remains unverified.

## Files changed
- `app/src/main/java/com/zenvyra/app/data/net/ProxyCandidateSelector.kt`
- `app/src/main/java/com/zenvyra/app/service/ProxyVpnService.kt`
- `app/src/test/java/com/zenvyra/app/ui/vm/SmartConnectShortlistTest.kt`
- `docs/STEP7_SMART_CONNECT_FAILOVER_AUDIT.md`
