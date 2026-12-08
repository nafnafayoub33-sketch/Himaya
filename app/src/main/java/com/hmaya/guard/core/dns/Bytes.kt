package com.hmaya.guard.core.dns

internal fun readU16(data: ByteArray, offset: Int): Int =
    ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

internal fun writeU16(data: ByteArray, offset: Int, value: Int) {
    data[offset] = (value ushr 8).toByte()
    data[offset + 1] = value.toByte()
}

/** Internet checksum (RFC 1071) helpers. */
internal object Checksum {

    fun sum(data: ByteArray, offset: Int, length: Int, initial: Long = 0L): Long {
        var sum = initial
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            sum += readU16(data, i)
            i += 2
        }
        if (i < end) sum += (data[i].toInt() and 0xFF) shl 8
        return sum
    }

    fun finish(sum: Long): Int {
        var folded = sum
        while (folded ushr 16 != 0L) folded = (folded and 0xFFFF) + (folded ushr 16)
        return folded.inv().toInt() and 0xFFFF
    }
}
