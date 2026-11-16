package com.example.util

import java.util.Locale

object PixCodeGenerator {

    private fun formatField(id: String, value: String): String {
        val len = String.format(Locale.US, "%02d", value.toByteArray(Charsets.UTF_8).size)
        return "$id$len$value"
    }

    fun calculateCRC16(payload: String): String {
        var crc = 0xFFFF
        val polynomial = 0x1021
        val bytes = payload.toByteArray(Charsets.UTF_8)
        for (b in bytes) {
            for (i in 0 until 8) {
                val bit = ((b.toInt() shr (7 - i)) and 1) == 1
                val c15 = ((crc shr 15) and 1) == 1
                crc = crc shl 1
                if (c15 xor bit) crc = crc xor polynomial
            }
        }
        crc = crc and 0xFFFF
        return String.format(Locale.US, "%04X", crc)
    }

    /**
     * Generates standard EMV BR Code (Pix Estático do Banco Central do Brasil).
     * 100% sem taxas de intermediação bancária.
     */
    fun generatePayload(
        pixKey: String,
        merchantName: String,
        merchantCity: String,
        amount: Double? = null,
        txId: String = "***"
    ): String {
        val cleanKey = pixKey.trim()
        if (cleanKey.isEmpty()) return ""

        val payloadFormat = formatField("00", "01")
        val merchantAccountInfo = formatField(
            "26",
            formatField("00", "br.gov.bcb.pix") +
                    formatField("01", cleanKey)
        )
        val merchantCategory = formatField("52", "0000")
        val transactionCurrency = formatField("53", "986") // Real Brasileiro (BRL)

        val amountField = if (amount != null && amount.isFinite() && amount > 0) {
            val formatted = String.format(Locale.US, "%.2f", amount)
            formatField("54", formatted)
        } else ""

        val countryCode = formatField("58", "BR")
        val cleanName = merchantName.trim().take(25).ifBlank { "RECEBEDOR" }
        val nameField = formatField("59", cleanName)

        val cleanCity = merchantCity.trim().take(15).ifBlank { "SAO PAULO" }
        val cityField = formatField("60", cleanCity)

        val cleanTxId = txId.trim().ifBlank { "***" }
        val additionalData = formatField("62", formatField("05", cleanTxId))

        val partial = payloadFormat +
                merchantAccountInfo +
                merchantCategory +
                transactionCurrency +
                amountField +
                countryCode +
                nameField +
                cityField +
                additionalData +
                "6304"

        val crc = calculateCRC16(partial)
        return partial + crc
    }
}
