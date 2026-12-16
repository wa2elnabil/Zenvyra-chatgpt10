# Stage 4 — VPN engine and service lifecycle audit

## Scope

Reviewed `ProxyVpnService`, `VpnController`, `CoreManager`, `Tun2Socks`, and `LibXrayBridge`. Changes in this stage are limited to service lifecycle coordination and cancellation safety. Kill-switch routing policy, DNS behavior, proxy protocols, and TUN address/routing configuration were not redesigned.

## Confirmed architecture

- `ProxyVpnService` owns the Android `ParcelFileDescriptor` for the TUN interface and serializes transport transitions with `transitionMutex`.
- `CoreManager` owns the data plane: tun2socks and the libXray-managed core.
- Startup is ordered as TUN establishment, tun2socks startup, Xray config test, Xray run, SOCKS listener readiness, and optional end-to-end proxy verification. The service publishes `CONNECTED` only after `CoreManager.start` returns.
- `VpnController` sends commands through service intents and observes status through the status AIDL interface.
- The VPN builder captures both IPv4 and IPv6 default routes. IPv6 is deliberately dropped by tun2socks when IPv6 forwarding is disabled, rather than excluded from the VPN routes.

## Confirmed defects and changes

### 1. Stale disconnect could override a newer connect — fixed

The disconnect intent previously launched an asynchronous coroutine that waited for `transitionMutex`, then unconditionally disconnected and stopped the service. A newer connect/recheck could arrive while that coroutine was waiting, but the stale disconnect would still run afterward.

Changes:
- Added a monotonically increasing command generation.
- Connect, recheck, disconnect, and revoke commands update the generation and desired connection state together under one synchronization lock.
- A queued disconnect/revoke now verifies that it is still the latest command before running.
- The disconnect path rechecks the generation after core shutdown. If a newer connect superseded it, the service leaves the TUN available for the new transition and does not stop itself.
- The TUN is retained during this short command handoff, avoiding an unnecessary clear-network interval when a connect supersedes a disconnect already in progress.

### 2. Automatic failover job was not owned by the service lifecycle — fixed

The health monitor launched failover in a detached scope coroutine. Explicit disconnect, new connect, recheck, revoke, and service destruction did not cancel that job.

Changes:
- Added a tracked `failoverJob`.
- Explicit lifecycle commands cancel it.
- The disconnect path, revoke handler, and `onDestroy` also cancel it.
- Health monitoring avoids launching a second active failover job.

### 3. Cancellation at native-startup boundary could publish stale CONNECTED — fixed

A connect request could be cancelled while native startup was completing. Since the code had no suspension point between the successful return from `CoreManager.start` and publishing `CONNECTED`, cancellation could otherwise go unnoticed at that boundary.

Changes:
- Added coroutine cancellation checks after `CoreManager.prepare` and after `CoreManager.start`.
- Both checks also verify that the service still wants a connection before proceeding.

## Remaining risks / not changed

- Native `LibXray` and tun2socks start/stop behavior cannot be fully validated without the bundled runtime, Android SDK, and a device/emulator.
- `cleanupTransport` has an 8-second stop timeout. If a native stop call stalls beyond that, the current implementation may proceed with TUN cleanup while native shutdown is incomplete. This needs device-level stress testing before changing the timeout or native shutdown strategy.
- `onDestroy` performs a bounded `runBlocking` shutdown on the service lifecycle thread. This is a potential responsiveness risk if native shutdown stalls; it was not changed without runtime evidence.
- The health monitor exits after scheduling failover. If there are no alternate candidates, `attemptFailover` publishes a warning and returns, but the monitor is not restarted. The existing comment says it will retry, which does not match the control flow. This is a confirmed health-monitor logic issue to address in the failover stage.
- When all failover proxy tests fail, `attemptFailover` falls back to the unverified TCP pool (`ranked.ifEmpty { pool }`). This conflicts with the nearby comment that failed candidates are excluded. It is recorded for the candidate-selection/failover stage rather than changed here.

## Verification

Passed:
- `bash -n gradlew scripts/*.sh`
- Android manifest XML parsing
- GitHub Actions workflow YAML parsing
- Isolated Kotlin syntax check for the synchronization/non-local-return pattern used by the guarded disconnect path
- Source archive integrity check after packaging

Not run:
- Gradle compilation, unit tests, lint, or APK assembly. The previous stage established that this environment has no configured Android SDK and cannot download the Gradle 8.11.1 distribution due unavailable network access.
- Native ABI/runtime checks or Android device tests.

**Stage 4 is source-audited but not compiler- or device-verified.**
