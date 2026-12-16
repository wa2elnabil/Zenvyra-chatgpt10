# Stage 3 — Architecture and state-management audit

## Scope

Reviewed the UI state aggregation, `AppViewModel`, `AppStore`, `VpnController`, the AIDL status bridge, `ProxyVpnService` lifecycle/transition coordination, `LastConnect`, and the `CoreManager` startup boundary. This stage is limited to state ownership and transition consistency; protocol parsing, tunnel internals, kill-switch policy, and Smart Connect ranking are reserved for their dedicated stages.

## Findings

### 1. Selection and connection policy were exposed as separate UI state streams

`AppViewModel.uiState` previously combined `selectedProfileId` and `settings` as independent `StateFlow` inputs. Workflows such as manual server selection changed the pinned profile / Smart Connect policy and selected profile in separate store calls. A collector could therefore render an intermediate combination—for example, a new pin with the previous selected profile.

**Change made:** introduced `ProfileSelectionSnapshot` and `AppStore.selection`, a single state stream containing `selectedProfileId` and `VpnSettings`. `uiState` now consumes this snapshot rather than combining the two independent streams. Added `updateSettingsAndSelectProfile()` for workflows that must persist both values before publishing the coherent snapshot. Applied it to manual server selection, Smart Connect winner selection, random country/server resolution, and manual-link import.

**Persistence limitation:** MMKV does not provide a multi-key transaction here. The method writes both keys before publishing one in-process snapshot, but a process crash between the two writes can still leave the persisted keys inconsistent. The change does not claim crash-atomic persistence.

### 2. The VPN service, not the UI, owns the actual tunnel state

`ProxyVpnService` owns the TUN descriptor, core lifecycle, `wantConnected`, and authoritative `VpnStatus`. `VpnController` forwards commands by service intents and observes state through AIDL callbacks. This is the correct ownership boundary: the UI does not mark a tunnel connected optimistically.

`CoreManager.start()` waits for the tun2socks startup, Xray config test and run, SOCKS listener readiness, and (when enabled) an end-to-end proxy request before returning. `ProxyVpnService` publishes `CONNECTED` only after that call succeeds.

### 3. Transition serialization exists but is distributed across jobs and flags

`ProxyVpnService.transitionMutex` serializes the main connect/disconnect transport operations. However, command handling also changes `wantConnected`, `lastProfile`, `lastSettings`, `pendingReconnect`, and `connectJob` outside that mutex. Cancellation is used to supersede previous connect jobs. This is workable but creates a more complex concurrency surface than a single serialized command owner. It merits a focused lifecycle review in the VPN-engine stage; no speculative rewrite was made here.

### 4. Service binding can briefly report a non-connected state during binder recovery

`VpnController.onBindingDied()` publishes `DISCONNECTED` and rebinds; `onServiceDisconnected()` publishes `ERROR`. Those are transport/binder lifecycle events, not proof that Android has removed the VPN interface. This can produce a temporary UI status mismatch during service-process recovery. It needs to be evaluated together with process-death and Always-on behavior in the VPN-engine stage.

### 5. Store synchronization is process-local

`AppStore` uses MMKV multi-process mode, but its `StateFlow`s are local to the UI process. The current service receives connection profile/settings through explicit intents and does not rely on observing UI-process flows, so this is not presently a service-state synchronization defect. Do not treat MMKV multi-process mode as cross-process StateFlow propagation.

## Files changed

- `app/src/main/java/com/zenvyra/app/data/store/AppStore.kt`
  - Added `ProfileSelectionSnapshot`, `selection`, and `updateSettingsAndSelectProfile()`.
  - Kept existing `settings` and `selectedProfileId` flows for existing consumers, updating the snapshot whenever either value changes.
- `app/src/main/java/com/zenvyra/app/ui/AppViewModel.kt`
  - Changed `uiState` aggregation to consume the coherent selection snapshot.
  - Updated coupled selection/policy workflows to publish one coherent snapshot.
- `docs/STEP3_ARCHITECTURE_STATE_AUDIT.md`
  - Recorded scope, findings, changes, and limitations.

## Verification and limitations

- Reviewed every direct mutation of `_settings` and `_selectedProfileId` in `AppStore`; snapshot synchronization was added to those mutation paths, including backup restore and selection repair.
- Reviewed all `AppStore` selection/settings call sites affected by coupled state transitions.
- Full Gradle compilation and unit tests remain unavailable in this environment for the Stage 2 reason: the Gradle wrapper distribution cannot be downloaded, and no Android SDK is installed. This stage is therefore source-reviewed, not compiler-verified.
- No claim is made that the app was installed or exercised on a device.

## Stage status

Architecture/state review and the targeted consistency fix are complete. The service lifecycle/binder recovery findings remain open for Stage 4; no VPN-engine or kill-switch behavior was changed in this stage.
