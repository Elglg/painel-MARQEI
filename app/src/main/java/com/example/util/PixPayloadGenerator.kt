package com.example.util

import java.util.Locale

/**
 * Utilitário para gerar a sequência Pix no padrão oficial EMV (BR Code / Pix Copia e Cola)
 * estabelecido pelo Banco Central do Brasil.
 */
object PixPayloadGenerator {

    /**
     * Gera o código Pix Copia e Cola completo com CRC16 válido.
     */
    fun generatePixPayload(
        key: String,
        name: String,
        city: String,
        amount: Double? = null,
        txId: String = "***"
    ): String {
        val sanitizedKey = key.trim()
        val sanitizedName = normalizeText(name, 25).ifBlank { "RECEBEDOR" }
        val sanitizedCity = normalizeText(city, 15).ifBlank { "SAO PAULO" }
        val sanitizedTxId = txId.filter { it.isLetterOrDigit() || it == '*' }.take(25).ifBlank { "***" }

        val sb = StringBuilder()

        // ID 00: Payload Format Indicator (fixo "01")
        appendEmvField(sb, "00", "01")

        // ID 26: Merchant Account Information
        val maiSb = StringBuilder()
        appendEmvField(maiSb, "00", "br.gov.bcb.pix")
        appendEmvField(maiSb, "01", sanitizedKey)
        appendEmvField(sb, "26", maiSb.toString())

        // ID 52: Merchant Category Code (0000)
        appendEmvField(sb, "52", "0000")

        // ID 53: Transaction Currency (986 = Real Brasileiro BRL)
        appendEmvField(sb, "53", "986")

        // ID 54: Transaction Amount
        if (amount != null && amount.isFinite() && amount > 0.0) {
            val formattedAmount = String.format(Locale.US, "%.2f", amount)
            appendEmvField(sb, "54", formattedAmount)
        }

        // ID 58: Country Code (BR)
        appendEmvField(sb, "58", "BR")

        // ID 59: Merchant Name
        appendEmvField(sb, "59", sanitizedName)

        // ID 60: Merchant City
        appendEmvField(sb, "60", sanitizedCity)

        // ID 62: Additional Data Field Template (txId)
        val addDataSb = StringBuilder()
        appendEmvField(addDataSb, "05", sanitizedTxId)
        appendEmvField(sb, "62", addDataSb.toString())

        // ID 63: CRC16 (inicia com ID "63" e tamanho "04", seguido pelo cálculo)
        sb.append("6304")
        val crc = calculateCRC16(sb.toString())
        sb.append(crc)

        return sb.toString()
    }

    private fun appendEmvField(sb: StringBuilder, id: String, value: String) {
        val lengthStr = String.format(Locale.US, "%02d", value.length)
        sb.append(id).append(lengthStr).append(value)
    }

    private fun normalizeText(text: String, maxLen: Int): String {
        val normalized = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
            .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
            .replace("[^a-zA-Z0-9 ]".toRegex(), "")
            .uppercase(Locale.US)
            .trim()
        return if (normalized.length > maxLen) normalized.substring(0, maxLen) else normalized
    }

    private fun calculateCRC16(payload: String): String {
        var crc = 0xFFFF
        val polynomial = 0x1021
        val bytes = payload.toByteArray(Charsets.ISO_8859_1)

        for (b in bytes) {
            for (i in 0 until 8) {
                val bit = ((b.toInt() shr (7 - i)) and 1) == 1
                val c15 = ((crc shr 15) and 1) == 1
                crc = crc shl 1
                if (c15 xor bit) {
                    crc = crc xor polynomial
                }
            }
        }
        crc = crc and 0xFFFF
        return String.format(Locale.US, "%04X", crc)
    }
}
