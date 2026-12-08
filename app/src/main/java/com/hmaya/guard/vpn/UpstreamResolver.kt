package com.hmaya.guard.vpn

import com.hmaya.guard.core.dns.DnsMessage
import com.hmaya.guard.core.dns.DnsProvider
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

/**
 * Forwards allowed DNS queries to the family DNS servers over plain UDP.
 * Sockets are [protect]ed so their traffic leaves the device directly instead of
 * looping back into the VPN. Never falls back to an unfiltered resolver.
 */
class UpstreamResolver(
    private val protect: (DatagramSocket) -> Boolean,
    private val provider: () -> DnsProvider,
) {

    private val addresses = ConcurrentHashMap<String, InetAddress>()

    /** Blocking. Returns the raw DNS response, or null if no family server answered. */
    fun resolve(query: ByteArray): ByteArray? {
        for (server in provider().serversWithFallback()) {
            exchange(addressOf(server), query)?.let { return it }
        }
        return null
    }

    private fun exchange(server: InetAddress, query: ByteArray): ByteArray? = try {
        DatagramSocket().use { socket ->
            if (!protect(socket)) return null
            socket.soTimeout = TIMEOUT_MS
            socket.connect(server, DNS_PORT)
            socket.send(DatagramPacket(query, query.size))
            val buffer = ByteArray(MAX_RESPONSE_BYTES)
            val packet = DatagramPacket(buffer, buffer.size)
            socket.receive(packet)
            buffer.copyOf(packet.length).takeIf { DnsMessage.isResponseTo(it, query) }
        }
    } catch (e: IOException) {
        null
    }

    /** Server entries are IP literals, so this never triggers a DNS lookup. */
    private fun addressOf(ip: String): InetAddress = addresses.getOrPut(ip) { InetAddress.getByName(ip) }

    private companion object {
        const val DNS_PORT = 53
        const val TIMEOUT_MS = 2_000
        const val MAX_RESPONSE_BYTES = 4_096
    }
}
