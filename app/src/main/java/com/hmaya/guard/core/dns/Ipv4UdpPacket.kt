package com.hmaya.guard.core.dns

/** An IPv4/UDP datagram as read from (or written to) the VPN TUN interface. */
class Ipv4UdpPacket(
    val sourceAddress: ByteArray,
    val destinationAddress: ByteArray,
    val sourcePort: Int,
    val destinationPort: Int,
    val payload: ByteArray,
) {

    /** Builds the reply packet: addresses and ports swapped, so the app accepts it. */
    fun reply(replyPayload: ByteArray): ByteArray =
        build(destinationAddress, sourceAddress, destinationPort, sourcePort, replyPayload)

    companion object {
        private const val IPV4_HEADER_SIZE = 20
        private const val UDP_HEADER_SIZE = 8
        private const val PROTOCOL_UDP = 17
        private const val FLAG_DONT_FRAGMENT = 0x4000
        private const val FRAGMENT_BITS = 0x3FFF
        private const val DEFAULT_TTL = 64

        /** Returns null unless [buffer] holds a complete, unfragmented IPv4 UDP packet. */
        fun parse(buffer: ByteArray, length: Int): Ipv4UdpPacket? {
            if (length < IPV4_HEADER_SIZE + UDP_HEADER_SIZE || length > buffer.size) return null
            val versionAndIhl = buffer[0].toInt() and 0xFF
            if (versionAndIhl ushr 4 != 4) return null
            val ihl = (versionAndIhl and 0x0F) * 4
            if (ihl < IPV4_HEADER_SIZE) return null
            val totalLength = readU16(buffer, 2)
            if (totalLength > length || totalLength < ihl + UDP_HEADER_SIZE) return null
            if (readU16(buffer, 6) and FRAGMENT_BITS != 0) return null
            if ((buffer[9].toInt() and 0xFF) != PROTOCOL_UDP) return null

            val udpLength = readU16(buffer, ihl + 4)
            if (udpLength < UDP_HEADER_SIZE || ihl + udpLength > totalLength) return null
            return Ipv4UdpPacket(
                sourceAddress = buffer.copyOfRange(12, 16),
                destinationAddress = buffer.copyOfRange(16, 20),
                sourcePort = readU16(buffer, ihl),
                destinationPort = readU16(buffer, ihl + 2),
                payload = buffer.copyOfRange(ihl + UDP_HEADER_SIZE, ihl + udpLength),
            )
        }

        /** Builds an IPv4/UDP packet with valid IP and UDP checksums. */
        fun build(
            source: ByteArray,
            destination: ByteArray,
            sourcePort: Int,
            destinationPort: Int,
            payload: ByteArray,
        ): ByteArray {
            require(source.size == 4 && destination.size == 4) { "IPv4 addresses expected" }
            val udpLength = UDP_HEADER_SIZE + payload.size
            val totalLength = IPV4_HEADER_SIZE + udpLength
            val packet = ByteArray(totalLength)

            packet[0] = 0x45
            writeU16(packet, 2, totalLength)
            writeU16(packet, 6, FLAG_DONT_FRAGMENT)
            packet[8] = DEFAULT_TTL.toByte()
            packet[9] = PROTOCOL_UDP.toByte()
            source.copyInto(packet, 12)
            destination.copyInto(packet, 16)
            writeU16(packet, 10, Checksum.finish(Checksum.sum(packet, 0, IPV4_HEADER_SIZE)))

            writeU16(packet, 20, sourcePort)
            writeU16(packet, 22, destinationPort)
            writeU16(packet, 24, udpLength)
            payload.copyInto(packet, IPV4_HEADER_SIZE + UDP_HEADER_SIZE)

            var pseudoHeader = Checksum.sum(source, 0, 4)
            pseudoHeader = Checksum.sum(destination, 0, 4, pseudoHeader)
            pseudoHeader += PROTOCOL_UDP + udpLength
            val udpChecksum = Checksum.finish(Checksum.sum(packet, IPV4_HEADER_SIZE, udpLength, pseudoHeader))
            writeU16(packet, 26, if (udpChecksum == 0) 0xFFFF else udpChecksum)
            return packet
        }
    }
}
