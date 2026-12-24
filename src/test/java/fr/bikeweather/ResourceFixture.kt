package fr.bikeweather

import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** Les tests JVM lisent les mêmes ressources que l’application sans émulateur. */
abstract class ResourceFixture {
    companion object {
        init {
            val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            val strings = mutableMapOf<Int, String>()
            val extra = if (BuildConfig.DEBUG) listOf("_debug") else emptyList()
            for (suffix in extra + listOf("", "_avatar", "_errors", "_outfit", "_story", "_today", "_trip", "_weather", "_week")) {
                val xml = requireNotNull(ResourceFixture::class.java.getResourceAsStream("/strings$suffix.xml"))
                val nodes = xml.use { parser.parse(it).getElementsByTagName("string") }
                for (i in 0 until nodes.length) {
                    val node = nodes.item(i) as Element
                    val key = node.getAttribute("name")
                    val value = node.textContent.removeSurrounding("\"")
                    val id = R.string::class.java.getField(key).getInt(null)
                    check(strings.put(id, value) == null) { key }
                }
            }
            Labels.read = { id ->
                val value = strings.getValue(id)
                if (value.startsWith("@string/")) strings.getValue(
                    R.string::class.java.getField(value.substringAfter('/')).getInt(null)
                ) else value
            }
        }
    }
}
