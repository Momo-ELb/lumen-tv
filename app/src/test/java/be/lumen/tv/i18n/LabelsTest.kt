package be.lumen.tv.i18n

import android.content.res.Resources
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.R
import be.lumen.tv.data.upload.PhoneTexts
import be.lumen.tv.model.DeviceType
import be.lumen.tv.model.InputAssignment
import be.lumen.tv.model.KeyAction
import be.lumen.tv.model.WallpaperRotation
import be.lumen.tv.remap.KeyNames
import be.lumen.tv.util.longDateFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

/**
 * Libellés construits dans le code (touches, actions, appareils, rotation, date, textes du téléphone) :
 * chacun suit la langue de la TV, en anglais, français et néerlandais.
 */
@RunWith(AndroidJUnit4::class)
class LabelsTest {

    private val res: Resources get() = ApplicationProvider.getApplicationContext<android.content.Context>().resources

    @Test
    @Config(qualifiers = "fr")
    fun en_francais() {
        assertEquals("Accueil (Home)", KeyNames.label(res, KeyEvent.KEYCODE_HOME, 0))
        assertEquals("Bouton rouge", KeyNames.label(res, KeyEvent.KEYCODE_PROG_RED, 0))
        assertEquals("Chiffre 7", KeyNames.label(res, KeyEvent.KEYCODE_7, 0))
        assertEquals("Touche spéciale (code 412)", KeyNames.label(res, KeyEvent.KEYCODE_UNKNOWN, 412))
        assertEquals("Ouvrir Netflix", KeyAction.OpenApp("com.netflix.ninja", "Netflix").label(res))
        assertEquals("Réglages rapides", KeyAction.QuickSettings.label(res))
        assertEquals("Décodeur TV", res.getString(DeviceType.BOX.labelRes))
        assertEquals("Chaque jour", res.getString(WallpaperRotation.DAILY.labelRes))
        assertEquals("Nintendo Switch 2", InputAssignment(DeviceType.SW2).displayName(res))
        assertEquals("Switch 2 du salon", InputAssignment(DeviceType.SW2, "Switch 2 du salon").displayName(res))
    }

    @Test
    @Config(qualifiers = "nl")
    fun in_het_nederlands() {
        assertEquals("Rode knop", KeyNames.label(res, KeyEvent.KEYCODE_PROG_RED, 0))
        assertEquals("Cijfer 3", KeyNames.label(res, KeyEvent.KEYCODE_3, 0))
        assertEquals("Netflix openen", KeyAction.OpenApp("com.netflix.ninja", "Netflix").label(res))
        assertEquals("Tv-decoder", res.getString(DeviceType.BOX.labelRes))
        assertEquals("Ander toestel", InputAssignment(DeviceType.OTHER).displayName(res))
    }

    @Test
    fun in_english_by_default() {
        assertEquals("Red button", KeyNames.label(res, KeyEvent.KEYCODE_PROG_RED, 0))
        assertEquals("Do nothing", KeyAction.Block.label(res))
        assertEquals("HDMI 2", KeyAction.Hdmi(2).label(res))
        assertEquals("TV box", res.getString(DeviceType.BOX.labelRes))
        assertEquals("Never", res.getString(WallpaperRotation.NEVER.labelRes))
        // Touche sans nom connu : nom Android (« Bookmark » sur la TV ; Robolectric ne donne que le numéro).
        assertTrue(KeyNames.label(res, KeyEvent.KEYCODE_BOOKMARK, 0).isNotBlank())
    }

    @Test
    fun la_date_suit_l_ordre_de_chaque_langue() {
        val day = LocalDate.of(2026, 12, 26)
        assertEquals("samedi 26 décembre", longDateFormat(Locale.FRENCH).format(day))
        assertEquals("zaterdag 26 december", longDateFormat(Locale.forLanguageTag("nl-BE")).format(day))
        assertTrue(longDateFormat(Locale.US).format(day).startsWith("Saturday, December 26"))
        // v1.0 : russe, espagnol, italien, turc et arabe ont leur propre ordre (jour et mois en toutes lettres).
        listOf("ru", "es", "it", "tr", "ar").forEach { tag ->
            val text = longDateFormat(Locale.forLanguageTag(tag)).format(day)
            assertTrue("$tag : $text", text.contains("26") && text.none { it in 'a'..'z' && tag == "ar" })
        }
    }

    @Test
    fun la_page_du_telephone_suit_la_langue_du_navigateur() {
        assertEquals("nl", PhoneTexts.language("nl-BE,nl;q=0.9,fr;q=0.8"))
        assertEquals("fr", PhoneTexts.language("fr-FR"))
        assertEquals("en", PhoneTexts.language("de-DE,de;q=0.9"))
        assertEquals("en", PhoneTexts.language(null))
        assertEquals("ar", PhoneTexts.language("ar-MA,ar;q=0.9,fr;q=0.8"))
        assertEquals("tr", PhoneTexts.language("tr-TR"))
        assertEquals("ru", PhoneTexts.language("ru"))
        assertEquals(8, PhoneTexts.languages.size)
        PhoneTexts.keys.forEach { key ->
            val texts = PhoneTexts.languages.map { PhoneTexts.get(key, it) }
            assertTrue("$key traduit dans les huit langues", texts.all { it.isNotBlank() })
            assertEquals("$key : une phrase par langue", texts.size, texts.toSet().size)
            assertNotEquals("$key : français ≠ anglais", texts[0], texts[1])
        }
        assertTrue(PhoneTexts.get("too_large", "de").contains("30 MB"))
    }
}
