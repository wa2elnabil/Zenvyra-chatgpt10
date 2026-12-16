package com.zenvyra.app.data.net

import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.ProxyProtocol

/** Shared, protocol-aware shortlist policy for Smart Connect and network-change rechecks. */
object ProxyCandidateSelector {
    private const val TCP_PROTOCOL_SHORTLIST = 3
    private const val PREVIOUS_LEADERS_PER_PROTOCOL = 2
    /** UDP-only profiles cannot be TCP-screened; bound their proxy-test cost. */
    private const val HYSTERIA2_SHORTLIST = 12

    /**
     * Hysteria2 is proxy-tested directly because TCP cannot screen QUIC/UDP; its
     * shortlist is bounded and favors previous leaders plus never/least-recently tested.
     * Each TCP-based protocol gets up to three TCP leaders and two previous proxy leaders.
     */
    fun buildShortlist(current: List<ProxyProfile>): List<ProxyProfile> {
        val selected = LinkedHashMap<String, ProxyProfile>()
        val groups = current.groupBy { it.protocol }

        val hysteria = groups[ProxyProtocol.HYSTERIA2].orEmpty()
        val hysteriaLeaders = hysteria
            .filter { it.lastHttpLatencyMs != null }
            .sortedWith(compareBy<ProxyProfile>({ it.lastHttpLatencyMs ?: Long.MAX_VALUE }, { it.name.lowercase() }))
            .take(PREVIOUS_LEADERS_PER_PROTOCOL)
        hysteriaLeaders.forEach { selected[it.id] = it }
        hysteria.asSequence()
            .filterNot { it.id in selected }
            // Prefer never-tested profiles, then the profiles whose last proxy test is oldest.
            .sortedWith(compareBy<ProxyProfile>({ it.lastProxyTestedAt ?: 0L }, { it.name.lowercase() }))
            .take((HYSTERIA2_SHORTLIST - selected.size).coerceAtLeast(0))
            .forEach { selected[it.id] = it }

        groups.filterKeys { it != ProxyProtocol.HYSTERIA2 }
            .toSortedMap(compareBy<ProxyProtocol> { it.name })
            .forEach { (_, nodes) ->
                nodes.filter { it.lastTcpLatencyMs != null }
                    .sortedWith(compareBy<ProxyProfile>({ it.lastTcpLatencyMs ?: Long.MAX_VALUE }, { it.name.lowercase() }))
                    .take(TCP_PROTOCOL_SHORTLIST)
                    .forEach { selected[it.id] = it }

                nodes.filter { it.lastHttpLatencyMs != null }
                    .sortedWith(compareBy<ProxyProfile>({ it.lastHttpLatencyMs ?: Long.MAX_VALUE }, { it.name.lowercase() }))
                    .take(PREVIOUS_LEADERS_PER_PROTOCOL)
                    .forEach { selected[it.id] = it }
            }
        return selected.values.toList()
    }
}
