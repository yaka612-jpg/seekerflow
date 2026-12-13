package com.seekerflow.app.wallet

import java.math.BigInteger

object Base58 {
    private const val ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"

    fun encode(input: ByteArray): String {
        if (input.isEmpty()) return ""
        var value = BigInteger(1, input)
        val sb = StringBuilder()
        val base = BigInteger.valueOf(58)
        while (value > BigInteger.ZERO) {
            val divRem = value.divideAndRemainder(base)
            value = divRem[0]
            sb.append(ALPHABET[divRem[1].toInt()])
        }
        var zeros = 0
        while (zeros < input.size && input[zeros].toInt() == 0) {
            zeros++
        }
        repeat(zeros) { sb.append('1') }
        return sb.reverse().toString()
    }

    fun shortAddress(addr: String): String {
        if (addr.length <= 10) return addr
        return "${addr.take(4)}...${addr.takeLast(4)}"
    }
}
