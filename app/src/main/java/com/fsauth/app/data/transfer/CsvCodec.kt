package com.fsauth.app.data.transfer

/**
 * Pure-Kotlin RFC 4180 CSV reader and writer supporting quoted fields,
 * escaped quotes (`""`), multiline cells, and UTF-8 BOM stripping.
 */
object CsvCodec {

    fun parseRows(rawText: String): List<List<String>> {
        val text = rawText.removePrefix("\uFEFF")
        if (text.isBlank()) return emptyList()

        val rows = ArrayList<List<String>>()
        var currentRow = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> {
                        if (field.isEmpty()) {
                            inQuotes = true
                        } else {
                            field.append(ch)
                        }
                    }
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < text.length && text[i + 1] == '\n') {
                            i++
                        }
                        currentRow.add(field.toString())
                        field.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) {
                            rows.add(currentRow)
                        }
                        currentRow = ArrayList()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) {
                            rows.add(currentRow)
                        }
                        currentRow = ArrayList()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotEmpty() }) {
                rows.add(currentRow)
            }
        }
        return rows
    }

    fun parseRecords(rawText: String): List<Map<String, String>> {
        val rows = parseRows(rawText)
        if (rows.size < 2) return emptyList()
        val headers = rows.first().map { it.trim().lowercase() }
        val records = ArrayList<Map<String, String>>(rows.size - 1)
        for (rowIndex in 1 until rows.size) {
            val row = rows[rowIndex]
            val map = LinkedHashMap<String, String>(headers.size)
            for (colIndex in headers.indices) {
                val key = headers[colIndex]
                if (key.isNotEmpty()) {
                    map[key] = row.getOrNull(colIndex).orEmpty()
                }
            }
            records.add(map)
        }
        return records
    }

    fun writeRows(headers: List<String>, rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.appendLine(headers.joinToString(",") { escapeCell(it) })
        for (row in rows) {
            sb.appendLine(row.joinToString(",") { escapeCell(it) })
        }
        return sb.toString()
    }

    private fun escapeCell(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuotes) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }
}
