package be.lumen.tv.i18n

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Spécification des langues : chaque texte de l'app (values/, anglais par défaut) existe aussi en
 * français, néerlandais, russe, espagnol, italien, turc et arabe (v1.0), aucune traduction ne reste orpheline,
 * et chaque traduction garde les mêmes paramètres (%1$s, %d…) que l'anglais.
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

    @Test
    fun les_langues_v1_traduisent_tous_les_textes() = listOf("ru", "es", "it", "tr", "ar").forEach { assertComplete("values-$it") }

    @Test
    fun chaque_traduction_garde_les_parametres_de_l_anglais() {
        val reference = texts("values")
        val problems = LANGUAGES.flatMap { lang ->
            texts("values-$lang").mapNotNull { (key, text) ->
                val expected = reference[key] ?: return@mapNotNull null
                if (params(expected) == params(text)) null else "$lang/$key : ${params(expected)} ≠ ${params(text)}"
            }
        }
        assertTrue("paramètres différents : $problems", problems.isEmpty())
    }

    private fun texts(folder: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, "$folder/strings.xml"))
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as org.w3c.dom.Element }
            .filter { it.getAttribute("translatable") != "false" }
            .associate { it.getAttribute("name") to it.textContent }
    }

    private fun params(text: String): List<String> = PARAM.findAll(text).map { it.value }.sorted().toList()

    private companion object {
        val LANGUAGES = listOf("fr", "nl", "ru", "es", "it", "tr", "ar")
        val PARAM = Regex("%(\\d+\\$)?[sd]|%%")
    }

    private fun assertComplete(folder: String) {
        val translated = keys(folder)
        val missing = default - translated
        val orphans = translated - default
        assertTrue("$folder : textes manquants $missing", missing.isEmpty())
        assertTrue("$folder : traductions sans texte par défaut $orphans", orphans.isEmpty())
    }
}
