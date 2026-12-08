package com.hmaya.guard.vpn

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import com.hmaya.guard.core.dns.DnsMessage
import com.hmaya.guard.core.dns.Ipv4UdpPacket
import com.hmaya.guard.core.filter.FilterPolicy
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Reads DNS queries from the TUN interface, answers blocked names locally with
 * NXDOMAIN and forwards the others to the family DNS provider.
 *
 * Only DNS traffic reaches the tunnel (the VPN routes just the virtual DNS server
 * and known public resolvers), so the rest of the device traffic is untouched.
 */
class DnsProxy(
    private val tunnel: ParcelFileDescriptor,
    private val policy: () -> FilterPolicy,
    private val resolver: UpstreamResolver,
) {

    private val output = FileOutputStream(tunnel.fileDescriptor)
    private val writeLock = Any()
    private val inFlight = Semaphore(MAX_IN_FLIGHT)

    /**
     * Blocking loop: call it on an IO thread. Returns when [scope] is cancelled or
     * the tunnel is closed. Uses poll() with a timeout so it never hangs on a closed fd.
     */
    fun run(scope: CoroutineScope) {
        val input = FileInputStream(tunnel.fileDescriptor)
        val buffer = ByteArray(FilterVpnService.MTU)
        val pollFd = StructPollfd().apply {
            fd = tunnel.fileDescriptor
            events = OsConstants.POLLIN.toShort()
        }
        val closedMask = OsConstants.POLLHUP or OsConstants.POLLERR or OsConstants.POLLNVAL

        while (scope.isActive) {
            val ready = try {
                Os.poll(arrayOf(pollFd), POLL_TIMEOUT_MS)
            } catch (e: ErrnoException) {
                if (e.errno == OsConstants.EINTR) continue else throw IOException("poll failed", e)
            }
            if (ready == 0) continue
            if (pollFd.revents.toInt() and closedMask != 0) return
            val length = input.read(buffer)
            if (length > 0) handlePacket(buffer, length, scope)
        }
    }

    private fun handlePacket(buffer: ByteArray, length: Int, scope: CoroutineScope) {
        // Anything that is not plain DNS over UDP (e.g. DNS-over-HTTPS to 8.8.8.8) is dropped.
        val packet = Ipv4UdpPacket.parse(buffer, length) ?: return
        if (packet.destinationPort != DNS_PORT) return
        val question = DnsMessage.parseQuestion(packet.payload) ?: return

        when (policy().checkDomain(question.name)) {
            is FilterPolicy.Verdict.Block -> {
                val answer = DnsMessage.buildEmptyResponse(packet.payload, question, DnsMessage.RCODE_NXDOMAIN)
                write(packet.reply(answer))
            }
            FilterPolicy.Verdict.Allow -> scope.launch {
                inFlight.withPermit {
                    val answer = resolver.resolve(packet.payload)
                        ?: DnsMessage.buildEmptyResponse(packet.payload, question, DnsMessage.RCODE_SERVFAIL)
                    write(packet.reply(answer))
                }
            }
        }
    }

    private fun write(packet: ByteArray) {
        try {
            synchronized(writeLock) { output.write(packet) }
        } catch (e: IOException) {
            // Tunnel closed while a query was in flight: nothing to answer any more.
        }
    }

    private companion object {
        const val DNS_PORT = 53
        const val POLL_TIMEOUT_MS = 1_000
        const val MAX_IN_FLIGHT = 64
    }
}
