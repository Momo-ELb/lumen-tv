package be.lumen.tv.model

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sérialisation des réglages : ce qui est écrit dans DataStore doit se relire à l'identique. */
class ModelsTest {

    private val allActions = listOf(
        KeyAction.Default,
        KeyAction.LumenHome,
        KeyAction.QuickSettings,
        KeyAction.Decoration,
        KeyAction.AllApps,
        KeyAction.NextInput,
        KeyAction.Mute,
        KeyAction.AndroidSettings,
        KeyAction.Block,
        KeyAction.Hdmi(3),
        KeyAction.OpenApp("com.netflix.ninja", "Netflix"),
    )

    @Test
    fun keyAction_serializeThenParse_givesSameAction() {
        allActions.forEach { action ->
            assertEquals("aller-retour de ${action.serialize()}", action, KeyAction.parse(action.serialize()))
        }
    }

    @Test
    fun keyAction_parse_unknownOrEmpty_isNull() {
        assertNull(KeyAction.parse(null))
        assertNull(KeyAction.parse(""))
        assertNull(KeyAction.parse("inconnu"))
        assertNull(KeyAction.parse("hdmi:abc"))
    }

    @Test
    fun keyAction_openApp_labelWithSeparator_survives() {
        val action = KeyAction.OpenApp("be.exemple", "Films | Séries")
        assertEquals(action, KeyAction.parse(action.serialize()))
    }

    @Test
    fun keyMapping_json_roundTrip() {
        val mapping = KeyMapping(KeyEvent.KEYCODE_PROG_RED, 0, KeyAction.Hdmi(1), KeyAction.QuickSettings)
        assertEquals(mapping, KeyMapping.fromJson(mapping.toJson()))

        val noLong = KeyMapping(KeyEvent.KEYCODE_HOME, 0, KeyAction.LumenHome, null)
        assertEquals(noLong, KeyMapping.fromJson(noLong.toJson()))
    }

    @Test
    fun keyMapping_id_usesKeyCode_orScanCodeForUnknownKeys() {
        assertEquals("k${KeyEvent.KEYCODE_PROG_RED}", KeyMapping(KeyEvent.KEYCODE_PROG_RED, 398).id)
        assertEquals("s412", KeyMapping(KeyEvent.KEYCODE_UNKNOWN, 412).id)
    }

    @Test
    fun keyMapping_isActive() {
        assertFalse(KeyMapping(KeyEvent.KEYCODE_PROG_RED).isActive)
        assertTrue(KeyMapping(KeyEvent.KEYCODE_PROG_RED, short = KeyAction.Mute).isActive)
        assertTrue(KeyMapping(KeyEvent.KEYCODE_PROG_RED, long = KeyAction.Mute).isActive)
    }

    @Test
    fun wallpaperChoice_serializeThenParse() {
        listOf(
            WallpaperChoice.None,
            WallpaperChoice.BuiltIn("montagne"),
            WallpaperChoice.Local("content://media/external/images/media/42"),
            WallpaperChoice.Uploaded("/data/user/0/be.lumen.tv/files/phone_photos/photo-1.jpg"),
        ).forEach { choice ->
            assertEquals(choice, WallpaperChoice.parse(choice.serialize()))
        }
        assertEquals(WallpaperChoice.None, WallpaperChoice.parse(null))
        assertEquals(WallpaperChoice.None, WallpaperChoice.parse("n'importe quoi"))
    }

    @Test
    fun inputAssignment_json_roundTrip() {
        val assignment = InputAssignment(DeviceType.SW2, "Switch 2 du salon", cecWake = false, gameMode = true, hideInKids = true)
        assertEquals(assignment, InputAssignment.fromJson(assignment.toJson()))
        assertEquals("Switch 2 du salon", assignment.displayName)
        assertEquals("Nintendo Switch 2", InputAssignment(DeviceType.SW2).displayName)
    }

    @Test
    fun inputAssignment_tileImage_roundTrip() {
        val withImage = InputAssignment(DeviceType.SW2, imagePath = "/data/user/0/be.lumen.tv/files/tile_images/tuile-1.jpg")
        assertTrue(withImage.hasImage)
        assertEquals(withImage, InputAssignment.fromJson(withImage.toJson()))
        assertFalse(InputAssignment(DeviceType.PS5).hasImage)
        // Ancien JSON sans clé « image » : pas d'image
        val legacy = org.json.JSONObject().put("type", "PS5")
        assertEquals("", InputAssignment.fromJson(legacy).imagePath)
    }

    @Test
    fun deviceType_guessFromCecName() {
        assertEquals(DeviceType.PS5, DeviceType.guessFromCec("PlayStation 5"))
        assertEquals(DeviceType.PS4, DeviceType.guessFromCec("PlayStation 4"))
        assertEquals(DeviceType.XSX, DeviceType.guessFromCec("XBOX"))
        assertEquals(DeviceType.SW, DeviceType.guessFromCec("NintendoSwitch"))
        assertEquals(DeviceType.ATV, DeviceType.guessFromCec("Apple TV"))
        assertNull(DeviceType.guessFromCec("Barre de son"))
        assertNull(DeviceType.guessFromCec(null))
    }
}
