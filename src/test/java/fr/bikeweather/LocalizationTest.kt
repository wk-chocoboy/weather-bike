package fr.bikeweather

import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element

class LocalizationTest {
    @Test fun languageAndFallback() {
        assertEquals(Locale.FRANCE, displayLocale(Locale.CANADA_FRENCH))
        assertEquals(Locale.UK, displayLocale(Locale.US))
        assertEquals(Locale.UK, displayLocale(Locale.GERMAN))
    }

    @Test fun datesAndPartialHours() {
        val date = LocalDateTime.of(2026, 12, 25, 9, 15)
        fun show(pattern: String, locale: Locale) =
            date.format(DateTimeFormatter.ofPattern(localPattern(pattern, locale), locale))
        assertEquals("9 h 15", show("H 'h' mm", Locale.FRANCE))
        assertEquals("09:15", show("H 'h' mm", Locale.UK))
        assertEquals("25 Dec 2026", show("dd/MM/yyyy", Locale.UK))
        assertEquals("25/12/2026", show("dd/MM/yyyy", Locale.FRANCE))
    }

    @Test fun translatedKeysArraysAndFormatArgumentsMatch() {
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val argument = Regex("""%[0-9$,.]*[dfs]""")
        fun structure(file: File): Map<String, Pair<Int, List<String>>> {
            val nodes = parser.parse(file).documentElement.childNodes
            return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }.associate {
                assertTrue(it.textContent.isNotBlank())
                it.getAttribute("name") to (it.getElementsByTagName("item").length to
                    argument.findAll(it.textContent).map { match -> match.value }.toList())
            }
        }
        for (variant in listOf("main", "debug")) {
            val res = File("src/$variant/res")
            val files = res.resolve("values").listFiles()!!.filter { it.name.startsWith("strings") }
            assertTrue(files.isNotEmpty())
            for (file in files) {
                assertEquals(file.name, structure(file), structure(res.resolve("values-fr/${file.name}")))
            }
        }
    }
}
