package be.lumen.tv.i18n

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Spécification des langues : chaque texte de l'app (values/, anglais par défaut) existe aussi en
 * français (values-fr) et en néerlandais (values-nl), et aucune traduction ne reste orpheline.
 */
class TranslationsSpecTest {

    private val res = listOf("src/main/res", "app/src/main/res").map(::File).first { it.isDirectory }

    private fun keys(folder: String): Set<String> {
        val file = File(res, "$folder/strings.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val result = mutableSetOf<String>()
        for (tag in listOf("string", "plurals", "string-array")) {
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as org.w3c.dom.Element
                if (el.getAttribute("translatable") != "false") result += el.getAttribute("name")
            }
        }
        return result
    }

    private val default = keys("values")

    @Test
    fun le_francais_traduit_tous_les_textes() = assertComplete("values-fr")

    @Test
    fun le_neerlandais_traduit_tous_les_textes() = assertComplete("values-nl")

    private fun assertComplete(folder: String) {
        val translated = keys(folder)
        val missing = default - translated
        val orphans = translated - default
        assertTrue("$folder : textes manquants $missing", missing.isEmpty())
        assertTrue("$folder : traductions sans texte par défaut $orphans", orphans.isEmpty())
    }
}
