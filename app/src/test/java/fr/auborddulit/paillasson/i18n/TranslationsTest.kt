package fr.auborddulit.paillasson.i18n

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Chaque traduction (values-<langue>/strings.xml) a exactement les mêmes textes que l'anglais
 * (values/strings.xml), avec les mêmes paramètres (%1$s, %2$d…). Garde-fou pour les contributions.
 */
class TranslationsTest {
    private val res = File("src/main/res")

    private class Texts(val strings: Map<String, String>, val plurals: Map<String, List<String>>)

    private fun read(file: File): Texts {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val strings = LinkedHashMap<String, String>()
        val plurals = LinkedHashMap<String, List<String>>()
        val nodes = doc.documentElement.childNodes
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as? Element ?: continue
            if (e.getAttribute("translatable") == "false") continue
            when (e.tagName) {
                "string" -> strings[e.getAttribute("name")] = e.textContent
                "plurals" -> {
                    val items = e.getElementsByTagName("item")
                    plurals[e.getAttribute("name")] = (0 until items.length).map { items.item(it).textContent }
                }
            }
        }
        return Texts(strings, plurals)
    }

    private fun placeholders(text: String): List<String> =
        Regex("%(\\d+\\$)?[sd]").findAll(text).map { it.value }.toList().sorted()

    @Test
    fun everyTranslationMatchesEnglish() {
        val english = read(File(res, "values/strings.xml"))
        val translations = res.listFiles { f -> f.isDirectory && f.name.startsWith("values-") }!!
            .map { File(it, "strings.xml") }
            .filter { it.exists() }
        assertTrue("Aucune traduction trouvée", translations.isNotEmpty())
        for (file in translations) {
            val lang = file.parentFile?.name.orEmpty()
            val t = read(file)
            assertEquals("$lang : textes", english.strings.keys.sorted(), t.strings.keys.sorted())
            assertEquals("$lang : pluriels", english.plurals.keys.sorted(), t.plurals.keys.sorted())
            for ((key, text) in english.strings) {
                assertEquals("$lang : paramètres de « $key »", placeholders(text), placeholders(t.strings.getValue(key)))
            }
        }
    }

    @Test
    fun everyTranslationIsDeclaredInLocaleConfig() {
        val config = File(res, "xml/locales_config.xml").readText()
        val langs = res.listFiles { f -> f.isDirectory && f.name.startsWith("values-") && File(f, "strings.xml").exists() }!!
            .map { it.name.removePrefix("values-").replace("-r", "-") }
        for (lang in langs + "en") {
            assertTrue("$lang absent de xml/locales_config.xml", config.contains("android:name=\"$lang\""))
        }
    }
}
