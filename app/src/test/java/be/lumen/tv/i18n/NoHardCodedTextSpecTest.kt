package be.lumen.tv.i18n

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Spécification des langues : l'interface ne contient aucun texte écrit en dur. Tout texte affiché vient des
 * fichiers strings.xml de res/values, values-fr et values-nl. Les noms de marque, les initiales des appareils
 * et les formats (« 7 °C », « HDMI 2 ») ne sont pas des textes à traduire.
 */
class NoHardCodedTextSpecTest {

    private val sources = listOf("src/main/java/be/lumen/tv", "app/src/main/java/be/lumen/tv").map(::File).first { it.isDirectory }

    /** Dossiers dont le code produit ce que voit l'utilisateur sur la TV. */
    private val scanned = listOf("ui", "remap", "dream", "MainViewModel.kt", "MainActivity.kt")

    private val literal = Regex(""""((?:[^"\\]|\\.)*)"""")
    private val accented = Regex("[À-ÿ…]")
    private val uiArgument = Regex("""(?:Text\(|text = |title = |subtitle = |contentDescription = |SectionLabel\(|toast\()"[A-Za-z]""")

    @Test
    fun aucun_texte_en_dur_dans_l_interface() {
        val offenders = scanned.map { File(sources, it) }
            .flatMap { if (it.isDirectory) it.walkTopDown().filter { f -> f.extension == "kt" }.toList() else listOf(it) }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { index, line ->
                    val code = line.trim()
                    // Commentaires et journaux de debug (jamais affichés) ne comptent pas.
                    if (code.startsWith("//") || code.startsWith("*") || code.startsWith("/**") || "Log." in code) {
                        return@mapIndexedNotNull null
                    }
                    val text = literal.findAll(line).map { it.groupValues[1] }.firstOrNull { accented.containsMatchIn(it) }
                    when {
                        text != null -> "${file.name}:${index + 1} « $text »"
                        uiArgument.containsMatchIn(line) -> "${file.name}:${index + 1} ${code.take(90)}"
                        else -> null
                    }
                }
            }
        assertTrue("Textes à déplacer dans strings.xml :\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
