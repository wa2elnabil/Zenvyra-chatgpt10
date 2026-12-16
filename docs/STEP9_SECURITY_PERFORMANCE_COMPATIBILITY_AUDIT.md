# Stage 9 — Security, Performance and Compatibility Audit

## Scope and evidence boundary

Reviewed the Stage 8 source archive, including the Android manifest, Gradle configuration, ProGuard rules, MMKV store, connection recovery files, diagnostic logging, subscription fetching, temporary-file writers, VPN foreground-service lifecycle, polling loops, native loading declarations, native-fetch script and prior architecture notes.

The source archive intentionally omits `app/libs/libXray.aar` and the four `libhev-socks5-tunnel.so` binaries. Consequently, native ELF headers, ABI contents, actual 16 KB page alignment, native dependency versions inside the artifacts, and native memory behavior could not be independently inspected. Existing architecture documentation states that the 64-bit hev binaries were checked for `0x4000` LOAD alignment, but the binary evidence is not present in this archive.

## Security assessment

### Confirmed positive controls

- `android:allowBackup="false"`; application data is not included in normal Android Auto Backup / device-transfer backup.
- Subscription/profile/settings data and service recovery JSON are written under app-private `filesDir`; MMKV is app-private and opened in multi-process mode for the UI and `:vpn` service.
- Release signing credentials are read from environment variables; no signing key or password is committed in the project.
- Native release artifacts are pinned by SHA-256 in `scripts/fetch-native-libs.sh`.
- HTTPS-to-HTTP subscription redirects are blocked. Custom headers are stripped when redirects cross origin.
- The VPN service is exported only because Android must bind to it and is protected by `android.permission.BIND_VPN_SERVICE`.
- LAN SOCKS sharing is documented and implemented with password authentication; blank password prevents creating the inbound.
- Native TUN configuration contains only the loopback SOCKS port and tunnel settings, not the server credential.

### Findings and risk

| Finding | Severity | Evidence / impact | Decision |
|---|---|---|---|
| Profile credentials and subscription URLs are persisted in MMKV; `last_connect.json` and `last_candidates.jsonl` also contain serialized profile data | Medium | App-private storage protects against ordinary cross-app access, but values are not application-layer encrypted. A rooted/compromised device or forensic extraction can expose them. Backup is disabled. | Documented; no ad-hoc encryption layer added. A Keystore-backed, multi-process storage migration needs a separate design and migration tests. |
| `usesCleartextTraffic="true"` and the subscription fetcher explicitly accept `http://` | High when an HTTP subscription is used; otherwise dormant | Subscription URLs and custom headers can be observed or modified on-path when a user configures plain HTTP. | Retained to avoid silently breaking the explicit HTTP subscription feature. HTTPS remains the recommended choice; HTTPS-to-HTTP redirects are already blocked. |
| Previous diagnostic logs could persist raw exception stack traces, share links, UUIDs, subscription URLs and query tokens | Medium | `DiagLog` was writing arbitrary messages and full crash traces; old log files were displayed in the Logs screen. | Fixed: centralized redaction on write and read, and crash handler now records exception class rather than arbitrary stack text. Core log display is redacted too. |
| Some Logcat calls emitted exception objects / profile labels | Low–Medium | Native/parser exceptions can contain server or configuration detail. | Fixed selected high-risk logging calls to record exception type rather than throwable contents or profile names. |
| `QUERY_ALL_PACKAGES` permission | Medium / distribution-policy concern | Needed by the per-app VPN allow/disallow feature to enumerate installed apps; it is sensitive and subject to Google Play declaration/review policy. | Retained because it supports an existing core feature. Do not request it if per-app routing is removed in a future product variant. |
| `CAMERA` permission | Low | Used for QR import; camera feature is declared optional. | Retained; request should remain runtime/on-demand only. |
| `android:exported="true"` on app entry points | Low–Medium | Launcher/deep-link activity, VPN system service, quick-settings tile and widget receiver are exported. VPN service is permission-protected; tile is permission-protected. Activity deep links are user-invoked import surfaces; widget receiver handles widget updates. | No broad export change made because each has a platform integration role. Validate imported URI parsing and widget broadcast behavior in final device tests. |
| No Gradle dependency-verification metadata or dependency lockfiles found | Medium supply-chain reproducibility gap | Maven dependencies resolve by declared versions but are not pinned by Gradle verification metadata/checksums in this repository. Native artifacts are checksum-pinned separately. | Documented; introducing verification metadata requires resolving the complete dependency graph in a network-enabled Gradle environment. |

### Logging fix details

- `DiagLog.redactForDisplay()` redacts proxy share links, web URLs (including subscription URL paths/query strings), common credential key/value pairs, URL basic-auth values and UUID-shaped credentials.
- Redaction runs before writing and again when reading, which also protects display of log files produced by older versions.
- `LogScreen` applies the same redaction to the Xray core log before displaying or sharing it.
- The crash handler no longer writes a full arbitrary stack trace to the persistent diagnostic file.
- Proxy test, core startup and subscription worker Logcat entries no longer attach throwable objects or user profile names in the affected paths.

This is defense-in-depth, not a guarantee that every third-party native log line is free of secrets. The native Xray log remains in app-private storage and is redacted in the UI; inspect it separately during security testing if native logging changes.

## Performance findings

- VPN traffic statistics are sampled once per second; notification refresh is throttled to every fifth tick. This is a bounded low-frequency loop, not an identified busy loop.
- Home connection elapsed-time display refreshes once per second only while connected.
- Health monitoring waits 20 seconds after connection and then normally probes every 60 seconds. Failed health checks are spaced by 8 seconds and failover is bounded by the candidate selector / proxy tester.
- TCP shortlist probing is bounded to 16 concurrent sockets; protocol-level proxy tests are batched in groups of five and retry failed non-config cases once.
- Subscription response bodies are capped at 5 MiB. HTTP connect/read/write timeouts are configured.
- Country database construction holds a large in-memory row list (initial capacity 400,000) and sorts it. This is an occasional update operation, not a connection-time hot path. No evidence in the source establishes a user-visible performance defect, and no rewrite is justified without profiling.
- Xray/Go native runtime memory and CPU use cannot be quantified from source alone. No benchmark or device trace was available.

No speculative performance changes were made. In particular, the 1 Hz traffic sampling and existing health-monitor intervals were retained because no measured bottleneck was demonstrated.

## Temporary files and storage

- TUN YAML is written to app-private `filesDir` and deleted on normal stop/failure. It contains tunnel parameters and loopback port, not proxy credentials.
- Xray assets and country database are stored in app-private files. Download `.tmp` files are used for replacement; failed downloads may leave non-sensitive partial temporary files until the next update/cleanup.
- Xray log is size-truncated by `CoreManager` when the next config is prepared; diagnostic log is capped at 200 KB.
- `last_connect.json` and `last_candidates.jsonl` contain full serialized profiles and therefore credentials. They are app-private but unencrypted; see medium finding above.

## Android / foreground-service compatibility

- `minSdk=24`, `targetSdk=35`, Java 17, and `FOREGROUND_SERVICE` plus `FOREGROUND_SERVICE_SPECIAL_USE` are declared.
- VPN service uses `foregroundServiceType="specialUse"`, includes the Android 14+ subtype property, and calls `ServiceCompat.startForeground` with the special-use type on supported versions.
- `POST_NOTIFICATIONS` is declared; notification permission UX must be confirmed on Android 13+ devices.
- Camera is optional; the app declares camera hardware features as not required.
- `allowBackup=false` avoids restoration of sensitive subscription/profile data.
- `minSdk=24` supports the Java APIs used by this source baseline, but actual Android 7–15/16 behavior was not emulator- or device-tested in this environment.

## ABI and 16 KB page compatibility

- Gradle config requests `arm64-v8a`, `armeabi-v7a`, `x86_64`, and `x86`, plus a universal APK.
- `TProxyService` loads `hev-socks5-tunnel` through `System.loadLibrary`; `libXray.aar` supplies the Go/JNI runtime.
- `scripts/fetch-native-libs.sh` pins the libXray and hev AAR downloads with SHA-256 checks and extracts the four ABI libraries.
- Those native binaries are absent from this source archive, so their actual ABI presence, ELF `PT_LOAD` alignment, and 16 KB page-size compatibility are **not verified in this audit**. The architecture note's historical 64-bit alignment claim is not a substitute for inspecting the exact release binaries.
- `jniLibs.useLegacyPackaging=true` affects APK packaging and is not proof of ELF 16 KB alignment.

## Changes made

1. Centralized diagnostic redaction and applied it to log writes, reads, core-log display, and sharing.
2. Removed full crash stack traces from persistent diagnostics.
3. Reduced selected Logcat exception output to exception class names and removed profile-name / URL detail from affected test paths.
4. Added unit tests for share-link, UUID, subscription URL and credential key/value redaction.

No encryption framework, new permissions, new background service, extra native dependency, or additional security subsystem was introduced.

## Validation and limitations

- Source ZIP integrity checked before editing.
- Static source searches performed for persistence, logging, temporary files, permissions, foreground-service declarations, native loading and polling loops.
- `bash -n` and XML/YAML checks are run as part of the stage validation report.
- Unit tests were added but not executed. Android SDK and native binaries are absent from this environment; Gradle distribution download remains unavailable. No clean build, emulator test, physical-device test, packet capture, memory/CPU/battery profile, native crash reproduction, ABI inspection, or 16 KB ELF check was performed.
