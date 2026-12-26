package io.github.rayzordragon.recipecatalog.translations

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CsvTest {

    @Test
    fun read_whatWriteWrote_givesTheSameRows() {
        val rows = listOf(listOf("a", "with, comma", "with \"quote\""), listOf("two\nlines", "", "¿ñ½ “x”"))

        val read = Csv.read(Csv.write(rows))

        assertEquals(rows, read)
    }

    @Test
    fun read_unixLineEndsNoByteOrderMarkAndNoLastLineEnd_readsEveryRow() {
        val read = Csv.read("a,b\n\"c\",\nd,e")

        assertEquals(listOf(listOf("a", "b"), listOf("c", ""), listOf("d", "e")), read)
    }

    @Test
    fun write_accentedText_startsWithAByteOrderMarkForExcel() {
        val csv = Csv.write(listOf(listOf("¿Ñ?")))

        assertTrue(csv.startsWith("\uFEFF"))
    }
}
