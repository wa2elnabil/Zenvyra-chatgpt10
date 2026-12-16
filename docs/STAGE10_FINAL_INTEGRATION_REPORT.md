# Stage 10 — Final integration and regression report

Date: 2026-12-16
Baseline: `zenvyra_step9_security_performance_compatibility_audited.zip`

## Executive result

The Stage 9 archive was received and its SHA-256 matched the Stage 9 delivery record. ZIP integrity passed. The combined source was reviewed for interactions among connection lifecycle, failover, kill-switch TUN retention, network callbacks, Smart Connect, diagnostic redaction, Android manifest declarations, build configuration, and the CI workflow.

No additional application-code change was justified by the checks possible in this environment. Two stale statements in `docs/TESTING.md` were corrected: it now distinguishes a failure-held blackhole TUN from an explicit user disconnect, and distinguishes bulk profile-test TCP concurrency (8) from Home Smart Connect TCP concurrency (16, with a 120-target cap). No application runtime source was changed in Stage 10.

**Build status: BLOCKED, not passed.** The Gradle wrapper attempted to download Gradle 8.11.1 but DNS resolution for `services.gradle.org` failed (`UnknownHostException`). No Android SDK is configured. Native AAR/`.so` dependencies are intentionally absent from the source archive. Therefore unit tests, lint, instrumentation tests, APK packaging, dependency resolution, native binary inspection, and runtime testing could not be completed here.

## Integration review

### Connection lifecycle and failover

- Service remains the source of truth for VPN status; UI obtains service state through the service interface.
- Connection attempts validate prepared Xray configuration before publishing `CONNECTED`; successful startup waits for the SOCKS listener in the core startup path.
- Generation checks and cancellation handling are present around connect/disconnect/revoke operations.
- Server switching retains the existing TUN while transport is replaced, avoiding a deliberate plain-network gap.
- Failover ranks alternatives only after protocol-level proxy testing; when no alternative passes, the current tunnel is retained and the health monitor continues retrying.
- Health monitoring is bounded by a 20-second initial delay and 60-second healthy interval; repeated failed probes are spaced by 8 seconds before failover is scheduled.

### Kill switch and network recovery

- The service's app-level failure hold is implemented by retaining the TUN without a reader when `wantConnected` and the kill-switch setting are both true.
- Explicit user stop/revoke is a separate path and releases the TUN.
- Underlying-network callbacks avoid reconnect loops while connecting/disconnecting and avoid retrying known configuration failures.
- Network-change quality selection uses actual proxy tests and falls back to the current profile if no alternative passes.
- These are source-level findings only; packet capture and Wi-Fi/mobile transitions were not executed.

### Smart Connect

- Home Smart Connect uses TCP screening only as a shortlist mechanism, then protocol-level proxy tests to choose the winner.
- Hysteria2 is excluded from TCP screening because it uses UDP/QUIC; it remains eligible for protocol-level proxy testing.
- TCP screening concurrency is 16, capped at 120 targets per run; HTTP proxy testing is batched by five.
- Bulk profile TCP testing in the Profiles screen is a separate path with concurrency eight.
- The winner is selected from successful proxy-response measurements, not TCP reachability alone.

### Diagnostics and persistence

- Diagnostic redaction is applied on write and read; the crash handler stores exception class rather than arbitrary stack text.
- The unit tests for diagnostic redaction exist in source but were not executed because Gradle could not start.
- Sensitive profile and subscription values remain app-private but are not application-layer encrypted, as documented in Stage 9.
- `allowBackup=false` remains set. HTTP subscriptions remain an explicitly supported, higher-risk configuration as documented in Stage 9.

## Checks actually executed

| Check | Result | Evidence / limitation |
|---|---|---|
| Stage 9 archive SHA-256 | PASS | Matches `66eddff1aa1efb2b89042e8060dba09ff568ef3cc862d12228952867f3f32498` |
| ZIP integrity | PASS | `unzip -t` reported no errors |
| Shell syntax | PASS | `bash -n gradlew scripts/*.sh` |
| Android manifest XML | Not yet independently rechecked in this stage | Stage 9 report records XML parse success; source remains present |
| Workflow YAML | Not yet independently rechecked in this stage | Workflow present; no CI execution available |
| Gradle clean build | BLOCKED | Wrapper download failed: `UnknownHostException: services.gradle.org` |
| JVM unit tests | NOT RUN | Gradle distribution unavailable |
| Android lint / static analysis | NOT RUN | Gradle distribution and Android SDK unavailable |
| Instrumentation tests | NOT RUN | No SDK/emulator/connected device |
| Dependency verification | NOT RUN | No Gradle dependency resolution; no Gradle verification metadata or lockfiles present |
| Native library verification | NOT RUN | No `libXray.aar` or `.so` files in source archive |
| APK generation | NOT GENERATED | Build blocked; no APK path exists |
| Emulator tests | NOT RUN | No emulator available |
| Physical-device tests | NOT RUN | No device attached; no physical-device claim is made |

## Requested scenario matrix

All scenarios below remain **unverified at runtime** in this environment. Source-level review is not equivalent to an automated, emulator, or physical-device test.

| Scenario | Runtime result | Required verification |
|---|---|---|
| Fresh installation | NOT RUN | Install debug APK on clean Android user/profile; confirm first-launch defaults and no stale state |
| VPN permission request | NOT RUN | Deny, grant, and revoke Android VPN consent; confirm status remains accurate |
| Manual connection | NOT RUN | Connect a known-good profile; verify tunnel, Xray core, SOCKS listener, and external IP |
| Manual disconnection | NOT RUN | Disconnect; verify core, tun2socks, foreground notification, and TUN are released |
| Reconnection | NOT RUN | Disconnect then reconnect; verify same selected profile is retained |
| Server switching | NOT RUN | Switch between known-good servers with kill switch both enabled and disabled |
| Smart Connect | NOT RUN | Confirm country filter, protocol-level proxy test, stable winner, and no TCP-only winner |
| Failed server handling | NOT RUN | Test dead endpoint, invalid config, auth failure, and all-alternates-failed behavior |
| Wi-Fi → mobile data | NOT RUN | Observe network callback, reconnection, and external IP transition |
| Mobile data → Wi-Fi | NOT RUN | Observe network callback, reconnection, and external IP transition |
| Kill switch | NOT RUN | Simulate proxy failure; confirm blackhole TUN remains until recovery or explicit stop |
| DNS leak | NOT RUN | Capture DNS path and run independent leak test while connected |
| IPv6 leak | NOT RUN | Verify IPv6 tunneled when enabled and blocked when disabled; packet capture required |
| Process termination and recovery | NOT RUN | Kill UI process without force-stopping service; reopen and verify service-reported state |
| Device reboot | NOT RUN | Verify expected service state and user-visible recovery after reboot |
| Theme persistence | NOT RUN | Change theme, restart app, confirm selection persists |
| Settings persistence | NOT RUN | Change settings, restart app/service, confirm values and effective behavior |
| Subscription import | NOT RUN | Import supported link and subscription formats; verify credentials are not logged |
| Subscription update | NOT RUN | Refresh valid, empty, truncated, and failed subscription responses |
| Application restart | NOT RUN | Restart UI while VPN is active and while disconnected |
| Repeated connect/disconnect | NOT RUN | Run repeated cycles; monitor stale jobs, leaked descriptors, and service processes |

## Severity and confirmed bugs

No new runtime bug was confirmed by executable tests in Stage 10. The two confirmed documentation defects were:

1. **Medium documentation risk:** the prior kill-switch test sentence incorrectly implied that the TUN should always close when the proxy stops. This conflated a failure-held blackhole TUN with explicit user disconnect. Corrected in `docs/TESTING.md`.
2. **Low documentation risk:** the prior concurrency statement omitted that the Profiles bulk-test path (8) and Home Smart Connect path (16, capped at 120 TCP targets) use different limits. Corrected in `docs/TESTING.md`.

No source-level finding justified an unverified runtime change. The previously documented Stage 9 risks remain open: plaintext HTTP subscription support, unencrypted app-private credential storage, absent Gradle dependency verification metadata/lockfiles, and unverified native ABI/16 KB alignment.

## Files changed in Stage 10

- `docs/TESTING.md` — corrected kill-switch failure-vs-user-stop expectations and clarified separate TCP concurrency limits.
- `docs/STAGE10_FINAL_INTEGRATION_REPORT.md` — this final integration and regression report.

No Kotlin, Java, manifest, Gradle, native, or CI workflow source was changed in Stage 10.

## Git diff summary

The supplied source archive has no `.git` directory, so a repository-native `git diff` and commit history comparison cannot be produced. Comparing the extracted Stage 9 archive with the Stage 10 working tree shows only the two documentation files listed above were added/modified.

## Outstanding release gates

Before treating this as a release candidate:

1. Run `./scripts/verify.sh` on a network-enabled host with JDK 17, Gradle 8.11.1, Android SDK 35/build tools, and native dependency download access.
2. Run `:app:testDebugUnitTest`, `:app:lintDebug`, and all debug APK variants; archive test and lint reports.
3. Inspect each APK's ABI contents and the exact native ELF `PT_LOAD` alignment for 16 KB page compatibility.
4. Execute the scenario matrix on an emulator and at least one physical Android device; use packet capture for DNS/IPv6/kill-switch claims.
5. Profile native memory, CPU, battery, repeated connect/disconnect, and process recovery on-device.
6. Add Gradle dependency verification metadata and lockfiles in a dependency-resolution environment, then validate the checked-in metadata in CI.

**Final disposition:** source-level integration review completed; documentation corrections applied; build, automated tests, APK, emulator, native binary, leak, and physical-device verification remain outstanding. This archive must not be represented as a successfully built or device-verified release.
