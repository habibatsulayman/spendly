package com.example.daily_expenses.data.backup

import com.example.daily_expenses.data.local.Expense

data class SpendlyBackupData(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val expenses: List<Expense>,
    val intPrefs: Map<String, Int> = emptyMap(),
    val longPrefs: Map<String, Long> = emptyMap(),
    val floatPrefs: Map<String, Float> = emptyMap(),
    val booleanPrefs: Map<String, Boolean> = emptyMap(),
    val stringPrefs: Map<String, String> = emptyMap()
)

private fun jsonString(value: String): String {
    val sb = StringBuilder(value.length + 2)
    sb.append('"')
    for (ch in value) {
        when (ch) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '\b' -> sb.append("\\b")
            '\u000C' -> sb.append("\\f")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> {
                if (ch.code < 0x20) {
                    sb.append(String.format("\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
    }
    sb.append('"')
    return sb.toString()
}

fun encodeBackupJson(backup: SpendlyBackupData): String {
    val sb = StringBuilder()
    sb.append("{\n")
    sb.append("  \"version\": ").append(backup.version).append(",\n")
    sb.append("  \"exportedAt\": ").append(backup.exportedAt).append(",\n")
    sb.append("  \"expenses\": [\n")
    backup.expenses.forEachIndexed { idx, e ->
        sb.append("    {\n")
        sb.append("      \"amount\": ").append(e.amount).append(",\n")
        sb.append("      \"category\": ").append(jsonString(e.category)).append(",\n")
        sb.append("      \"description\": ").append(jsonString(e.description)).append(",\n")
        sb.append("      \"date\": ").append(e.date).append(",\n")
        sb.append("      \"bucket\": ").append(jsonString(e.bucket)).append(",\n")
        sb.append("      \"isSorted\": ").append(e.isSorted).append("\n")
        sb.append("    }").append(if (idx < backup.expenses.lastIndex) "," else "").append("\n")
    }
    sb.append("  ],\n")
    sb.append("  \"prefs\": {\n")
    appendPrimitiveMap(sb, "int", backup.intPrefs) { it.toString() }
    sb.append(",\n")
    appendPrimitiveMap(sb, "long", backup.longPrefs) { it.toString() }
    sb.append(",\n")
    appendPrimitiveMap(sb, "float", backup.floatPrefs) { it.toString() }
    sb.append(",\n")
    appendPrimitiveMap(sb, "boolean", backup.booleanPrefs) { it.toString() }
    sb.append(",\n")
    appendPrimitiveMap(sb, "string", backup.stringPrefs) { jsonString(it) }
    sb.append("\n  }\n")
    sb.append("}")
    return sb.toString()
}

private fun <T> appendPrimitiveMap(
    sb: StringBuilder,
    key: String,
    map: Map<String, T>,
    formatter: (T) -> String
) {
    sb.append("    ").append(jsonString(key)).append(": {")
    val entries = map.entries.toList()
    entries.forEachIndexed { idx, (k, v) ->
        if (idx == 0) sb.append("\n")
        sb.append("      ").append(jsonString(k)).append(": ").append(formatter(v))
        sb.append(if (idx < entries.lastIndex) ",\n" else "\n    ")
    }
    sb.append("}")
}

@Suppress("UNCHECKED_CAST")
fun decodeBackupJson(rawJson: String): SpendlyBackupData {
    val root = JsonParser(rawJson).parseValue() as? Map<String, Any?>
        ?: throw IllegalArgumentException("Invalid backup JSON")

    val version = (root["version"] as? Number)?.toInt() ?: 1
    val exportedAt = (root["exportedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()

    val rawExpenses = root["expenses"] as? List<Any?> ?: emptyList()
    val expenses = rawExpenses.mapNotNull { item ->
        val obj = item as? Map<String, Any?> ?: return@mapNotNull null
        Expense(
            id = 0,
            amount = (obj["amount"] as? Number)?.toDouble() ?: 0.0,
            category = obj["category"] as? String ?: "",
            description = obj["description"] as? String ?: "",
            date = (obj["date"] as? Number)?.toLong() ?: System.currentTimeMillis(),
            bucket = obj["bucket"] as? String ?: "Expense",
            isSorted = obj["isSorted"] as? Boolean ?: true
        )
    }

    val prefsObj = root["prefs"] as? Map<String, Any?> ?: emptyMap()
    val intPrefs = (prefsObj["int"] as? Map<String, Any?>).orEmpty()
        .mapNotNull { (k, v) -> (v as? Number)?.toInt()?.let { k to it } }.toMap()
    val longPrefs = (prefsObj["long"] as? Map<String, Any?>).orEmpty()
        .mapNotNull { (k, v) -> (v as? Number)?.toLong()?.let { k to it } }.toMap()
    val floatPrefs = (prefsObj["float"] as? Map<String, Any?>).orEmpty()
        .mapNotNull { (k, v) -> (v as? Number)?.toFloat()?.let { k to it } }.toMap()
    val booleanPrefs = (prefsObj["boolean"] as? Map<String, Any?>).orEmpty()
        .mapNotNull { (k, v) -> (v as? Boolean)?.let { k to it } }.toMap()
    val stringPrefs = (prefsObj["string"] as? Map<String, Any?>).orEmpty()
        .mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()

    return SpendlyBackupData(
        version = version,
        exportedAt = exportedAt,
        expenses = expenses,
        intPrefs = intPrefs,
        longPrefs = longPrefs,
        floatPrefs = floatPrefs,
        booleanPrefs = booleanPrefs,
        stringPrefs = stringPrefs
    )
}

private class JsonParser(private val input: String) {
    private var pos = 0

    fun parseValue(): Any? {
        skipWhitespace()
        if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
        return when (val ch = input[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't', 'f' -> parseBoolean()
            'n' -> parseNull()
            '-', in '0'..'9' -> parseNumber()
            else -> throw IllegalArgumentException("Unexpected character '$ch' at $pos")
        }
    }

    private fun parseObject(): Map<String, Any?> {
        pos++ // '{'
        skipWhitespace()
        val map = linkedMapOf<String, Any?>()
        if (pos < input.length && input[pos] == '}') {
            pos++
            return map
        }
        while (pos < input.length) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            if (pos >= input.length || input[pos] != ':') {
                throw IllegalArgumentException("Expected ':' at $pos")
            }
            pos++
            val value = parseValue()
            map[key] = value
            skipWhitespace()
            if (pos < input.length && input[pos] == ',') {
                pos++
            } else if (pos < input.length && input[pos] == '}') {
                pos++
                return map
            } else {
                throw IllegalArgumentException("Expected ',' or '}' at $pos")
            }
        }
        throw IllegalArgumentException("Unterminated object")
    }

    private fun parseArray(): List<Any?> {
        pos++ // '['
        skipWhitespace()
        val list = mutableListOf<Any?>()
        if (pos < input.length && input[pos] == ']') {
            pos++
            return list
        }
        while (pos < input.length) {
            list.add(parseValue())
            skipWhitespace()
            if (pos < input.length && input[pos] == ',') {
                pos++
            } else if (pos < input.length && input[pos] == ']') {
                pos++
                return list
            } else {
                throw IllegalArgumentException("Expected ',' or ']' at $pos")
            }
        }
        throw IllegalArgumentException("Unterminated array")
    }

    private fun parseString(): String {
        if (input[pos] != '"') throw IllegalArgumentException("Expected '\"' at $pos")
        pos++
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= input.length) throw IllegalArgumentException("Unterminated escape")
                    when (val esc = input[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = input.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    private fun parseBoolean(): Boolean {
        return if (input.startsWith("true", pos)) {
            pos += 4
            true
        } else if (input.startsWith("false", pos)) {
            pos += 5
            false
        } else {
            throw IllegalArgumentException("Invalid boolean at $pos")
        }
    }

    private fun parseNull(): Any? {
        if (input.startsWith("null", pos)) {
            pos += 4
            return null
        }
        throw IllegalArgumentException("Invalid null at $pos")
    }

    private fun parseNumber(): Number {
        val start = pos
        while (pos < input.length && (input[pos] in '0'..'9' || input[pos] in listOf('-', '+', '.', 'e', 'E'))) {
            pos++
        }
        val raw = input.substring(start, pos)
        return if (raw.contains('.') || raw.contains('e') || raw.contains('E')) {
            raw.toDouble()
        } else {
            raw.toLong()
        }
    }

    private fun skipWhitespace() {
        while (pos < input.length && input[pos].isWhitespace()) {
            pos++
        }
    }
}
