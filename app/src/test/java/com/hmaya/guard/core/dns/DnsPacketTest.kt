package com.hmaya.guard.core.dns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsPacketTest {

    /** Standard query, id 0xABCD, RD set, one question "www.Example.com" type A, plus an EDNS OPT record. */
    private fun query(name: String = "www.Example.com", type: Int = 1): ByteArray {
        val bytes = mutableListOf(0xAB, 0xCD, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x01)
        name.split('.').forEach { label ->
            bytes += label.length
            label.forEach { bytes += it.code }
        }
        bytes += listOf(0x00, type ushr 8, type and 0xFF, 0x00, 0x01)
        bytes += listOf(0x00, 0x00, 0x29, 0x04, 0xD0, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00) // OPT
        return ByteArray(bytes.size) { bytes[it].toByte() }
    }

    @Test fun `parses the question name in lower case`() {
        val question = DnsMessage.parseQuestion(query())
        assertNotNull(question)
        assertEquals("www.example.com", question!!.name)
        assertEquals(1, question.type)
    }

    @Test fun `rejects responses and truncated packets`() {
        val response = query().also { it[2] = (it[2].toInt() or 0x80).toByte() }
        assertNull(DnsMessage.parseQuestion(response))
        assertNull(DnsMessage.parseQuestion(query().copyOf(14)))
    }

    @Test fun `builds an nxdomain reply that echoes id and question`() {
        val q = query()
        val question = DnsMessage.parseQuestion(q)!!
        val reply = DnsMessage.buildEmptyResponse(q, question, DnsMessage.RCODE_NXDOMAIN)

        assertTrue(DnsMessage.isResponseTo(reply, q))
        assertEquals(DnsMessage.RCODE_NXDOMAIN, DnsMessage.rcodeOf(reply))
        assertEquals(0x01, reply[2].toInt() and 0x01) // RD copied
        assertEquals(question.endOffset, reply.size)  // additional OPT record removed
        assertEquals(0, readU16(reply, 10))
    }

    @Test fun `ipv4 udp packet round trip with valid checksums`() {
        val src = byteArrayOf(10, 111, 222.toByte(), 1)
        val dst = byteArrayOf(10, 111, 222.toByte(), 2)
        val payload = query()
        val raw = Ipv4UdpPacket.build(src, dst, 40000, 53, payload)

        assertEquals(0, Checksum.finish(Checksum.sum(raw, 0, 20)))
        var pseudo = Checksum.sum(src, 0, 4)
        pseudo = Checksum.sum(dst, 0, 4, pseudo) + 17 + (raw.size - 20)
        assertEquals(0, Checksum.finish(Checksum.sum(raw, 20, raw.size - 20, pseudo)))

        val parsed = Ipv4UdpPacket.parse(raw, raw.size)!!
        assertArrayEquals(src, parsed.sourceAddress)
        assertArrayEquals(dst, parsed.destinationAddress)
        assertEquals(40000, parsed.sourcePort)
        assertEquals(53, parsed.destinationPort)
        assertArrayEquals(payload, parsed.payload)

        val replyRaw = parsed.reply(byteArrayOf(1, 2, 3))
        val reply = Ipv4UdpPacket.parse(replyRaw, replyRaw.size)!!
        assertArrayEquals(dst, reply.sourceAddress)
        assertEquals(53, reply.sourcePort)
        assertEquals(40000, reply.destinationPort)
    }

    @Test fun `ignores non udp and fragmented packets`() {
        val raw = Ipv4UdpPacket.build(ByteArray(4), ByteArray(4), 1, 53, query())
        val tcp = raw.copyOf().also { it[9] = 6 }
        assertNull(Ipv4UdpPacket.parse(tcp, tcp.size))
        val fragment = raw.copyOf().also { it[6] = 0x20 } // More Fragments flag
        assertNull(Ipv4UdpPacket.parse(fragment, fragment.size))
    }

    @Test fun `fallback servers start with the chosen provider`() {
        val servers = DnsProvider.ADGUARD_FAMILY.serversWithFallback()
        assertEquals(DnsProvider.ADGUARD_FAMILY.servers, servers.take(2))
        assertTrue(servers.containsAll(DnsProvider.CLEANBROWSING_FAMILY.servers))
        assertEquals(DnsProvider.DEFAULT, DnsProvider.fromName("unknown"))
    }
}
