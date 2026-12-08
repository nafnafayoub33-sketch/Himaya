package com.hmaya.guard.core.dns

import java.util.Locale

/** Minimal DNS wire-format helpers: read the question of a query and build local answers. */
object DnsMessage {

    const val HEADER_SIZE = 12
    const val RCODE_SERVFAIL = 2
    const val RCODE_NXDOMAIN = 3

    private const val FLAG_QR = 0x8000
    private const val FLAG_RA = 0x0080
    private const val MASK_OPCODE_AND_RD = 0x7900
    private const val MAX_NAME_LENGTH = 253

    /** @property endOffset offset of the first byte after the question section. */
    data class Question(val name: String, val type: Int, val endOffset: Int)

    /**
     * Parses the first question of a DNS query.
     * Returns null for responses, malformed packets and compressed names (never used in queries).
     */
    fun parseQuestion(message: ByteArray): Question? {
        if (message.size < HEADER_SIZE + 5) return null
        if (readU16(message, 2) and FLAG_QR != 0) return null
        if (readU16(message, 4) < 1) return null

        var pos = HEADER_SIZE
        val name = StringBuilder()
        while (true) {
            if (pos >= message.size) return null
            val labelLength = message[pos].toInt() and 0xFF
            pos++
            if (labelLength == 0) break
            if (labelLength and 0xC0 != 0) return null
            if (pos + labelLength > message.size) return null
            if (name.isNotEmpty()) name.append('.')
            for (i in 0 until labelLength) name.append((message[pos + i].toInt() and 0xFF).toChar())
            pos += labelLength
            if (name.length > MAX_NAME_LENGTH) return null
        }
        if (pos + 4 > message.size) return null
        return Question(name.toString().lowercase(Locale.ROOT), readU16(message, pos), pos + 4)
    }

    /** Builds a reply that echoes the query header and question, with [rcode] and no records. */
    fun buildEmptyResponse(query: ByteArray, question: Question, rcode: Int): ByteArray {
        val response = query.copyOf(question.endOffset)
        val flags = FLAG_QR or (readU16(query, 2) and MASK_OPCODE_AND_RD) or FLAG_RA or (rcode and 0xF)
        writeU16(response, 2, flags)
        writeU16(response, 4, 1)
        writeU16(response, 6, 0)
        writeU16(response, 8, 0)
        writeU16(response, 10, 0)
        return response
    }

    fun rcodeOf(message: ByteArray): Int = readU16(message, 2) and 0xF

    fun isResponseTo(response: ByteArray, query: ByteArray): Boolean =
        response.size >= HEADER_SIZE && query.size >= 2 &&
            response[0] == query[0] && response[1] == query[1] &&
            readU16(response, 2) and FLAG_QR != 0
}
