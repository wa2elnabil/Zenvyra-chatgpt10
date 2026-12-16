# Stage 5 — Kill switch, routing, DNS and leak-path audit

## Scope

Reviewed `ProxyVpnService`, `CoreManager`, `Tun2Socks`, `TunAddresses`, `LibXrayBridge`, `XrayConfigBuilder`, and the existing DNS/TUN configuration tests. Changes in this stage are limited to `ProxyVpnService.kt`.

## Confirmed issue fixed: loss-of-network released the kill-switch TUN

Before this change, `connect()` set `pendingReconnect = true` when Android reported no Internet-capable active network, then threw. The generic failure handler explicitly excluded this condition from `keepTun`, so `cleanupTransport(keepTun = false)` closed the VPN interface even when `killSwitch` was enabled. That created a direct-network fallback window while the service was waiting to reconnect.

The failure handler now keeps the blackhole TUN for transient failures whenever the kill switch is enabled. Permanent configuration failures still release it. The app package is explicitly excluded from the VPN in the normal and disallow-list modes, so Zenvyra's own service/network control path remains able to reconnect while other app traffic is held.

## Confirmed issue fixed: same-network capability transition could be missed

The network callback previously reacted to `onAvailable` only. A network can retain the same `Network` object while its capabilities change. If a reconnect was pending, the early same-network return could prevent retrying. The callback now also observes `onCapabilitiesChanged` when the network gains `NET_CAPABILITY_INTERNET`, and allows a pending reconnect to proceed even when the `Network` object is unchanged.

## Existing protections verified by source inspection

- IPv4 default route `0.0.0.0/0` and IPv6 default route `::/0` are installed in the VPN interface.
- IPv6 remains captured even when IPv6 forwarding is disabled; tun2socks omits its IPv6 tunnel address in that mode, so captured IPv6 packets are not forwarded outside the tunnel.
- `Builder.setBlocking(true)` is used.
- Zenvyra's own package is excluded from the VPN in the OFF and DISALLOW per-app modes; ALLOW mode adds only explicitly selected packages.
- Xray's DNS configuration uses a DNS outbound for non-PLAIN DNS modes and routes port-53 traffic to that outbound. Existing unit tests cover DoH entry generation and DNS interception, and PLAIN mode behavior.
- Xray's native dialer/listener protector delegates to `VpnService.protect(fd)`.

## Not changed / not proven

- No packet capture or physical-device leak test was possible. Source inspection cannot prove absence of DNS, IPv6, WebRTC, or OEM-specific leaks on a real device.
- Split DNS intentionally has a separate domestic resolver path; its routing/privacy behavior needs dedicated test cases before making stronger claims.
- `TunAddresses.normalizeDns` falls back to `1.1.1.1` when the configured DoH endpoint hostname is not an IP literal. This is the Android VPN DNS server address; Xray retains the configured DoH endpoint separately. This fallback behavior was not changed in this stage.
- Full Android compilation, unit tests, and device testing remain blocked by the missing Android SDK and unavailable Gradle distribution in this environment.

## Result

Two targeted lifecycle/network-recovery fixes were made. No changes were made to the TUN address scheme, route coverage, DNS provider selection, Xray routing rules, or native tun2socks configuration.
