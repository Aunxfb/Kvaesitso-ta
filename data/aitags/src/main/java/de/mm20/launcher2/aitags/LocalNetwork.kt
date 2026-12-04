package de.mm20.launcher2.aitags

import java.net.URI
import java.net.URISyntaxException

/**
 * Whether [baseUrl] points at a device on the local network.
 *
 * Android 17 (target SDK 37) blocks local-network sockets unless the app holds
 * `ACCESS_LOCAL_NETWORK`. Blocked TCP connections surface as timeouts, so the UI and the runner
 * need to recognise a local endpoint before blaming the backend.
 */
fun isLocalNetworkHost(baseUrl: String): Boolean {
    val host = hostOf(baseUrl) ?: return false
    if (host.equals("localhost", ignoreCase = true)) return true
    if (host.endsWith(".local", ignoreCase = true)) return true

    val ipv4 = parseIpv4(host)
    if (ipv4 != null) {
        val (a, b) = ipv4
        return a == 10 ||
                a == 127 ||
                (a == 192 && b == 168) ||
                (a == 172 && b in 16..31) ||
                (a == 169 && b == 254)
    }

    if (!host.contains(':')) return false
    val ipv6 = host.lowercase()
    return ipv6 == "::1" ||
            ipv6 == "0:0:0:0:0:0:0:1" ||
            ipv6.startsWith("fe80:") ||
            ipv6.startsWith("fc") ||
            ipv6.startsWith("fd")
}

private fun hostOf(baseUrl: String): String? = try {
    URI(baseUrl.trim()).host?.removeSurrounding("[", "]")
} catch (e: URISyntaxException) {
    null
}

private fun parseIpv4(host: String): Pair<Int, Int>? {
    val parts = host.split('.')
    if (parts.size != 4) return null
    val octets = parts.map { part ->
        part.toIntOrNull()?.takeIf { it in 0..255 } ?: return null
    }
    return octets[0] to octets[1]
}
