package io.github.rayzordragon.recipecatalog.translations

/** Reads and writes CSV as spreadsheets do (RFC 4180): quoted cells may hold commas, quotes and line breaks. */
object Csv {

    /** Starts with a byte order mark, without which Excel misreads accented letters. */
    fun write(rows: List<List<String>>): String =
        rows.joinToString("\r\n", prefix = BOM, postfix = "\r\n") { row -> row.joinToString(",", transform = ::quote) }

    fun read(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        val source = text.removePrefix(BOM)

        fun endRow() {
            row += cell.toString()
            cell.clear()
            // A blank line is no row.
            if (row.size > 1 || row.single().isNotEmpty()) rows += row
            row = mutableListOf()
        }

        while (i < source.length) {
            val c = source[i]
            when {
                quoted && c == '"' && source.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
                quoted -> cell.append(c)
                c == ',' -> { row += cell.toString(); cell.clear() }
                c == '\n' -> endRow()
                c == '\r' -> if (source.getOrNull(i + 1) != '\n') endRow()
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    private fun quote(cell: String): String =
        if (cell.any { it in ",\"\r\n" }) "\"" + cell.replace("\"", "\"\"") + "\"" else cell

    private const val BOM = "\uFEFF"
}
