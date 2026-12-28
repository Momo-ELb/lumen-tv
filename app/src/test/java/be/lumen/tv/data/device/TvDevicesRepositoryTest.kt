package be.lumen.tv.data.device

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.media.AudioDeviceInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.lumen.tv.R
import be.lumen.tv.data.gallery.ServerError
import be.lumen.tv.data.gallery.ServerException
import be.lumen.tv.data.net.HttpResponse
import be.lumen.tv.model.BtKind
import be.lumen.tv.model.TvApp
import be.lumen.tv.support.FakeGallery
import be.lumen.tv.support.FakeHttp
import be.lumen.tv.support.Fixtures
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowBluetoothDevice
import java.io.IOException

/** Contrôle IP Bravia (réseau factice), Bluetooth, sorties audio et apps de recopie d'écran. */
@RunWith(AndroidJUnit4::class)
class TvDevicesRepositoryTest {

    private lateinit var app: Application
    private val http = FakeHttp(FakeGallery::allRoutes)
    private lateinit var repo: TvDevicesRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        repo = TvDevicesRepository(app, http)
    }

    private fun errorOf(block: suspend () -> Unit): ServerError? = runBlocking {
        try {
            block()
            null
        } catch (e: ServerException) {
            e.error
        }
    }

    @Test
    fun bravia_modele_veille_et_ecran_eteint() = runBlocking {
        assertEquals("KD-55AG9", TvDevicesRepository.modelOf(repo.bravia(FakeGallery.BRAVIA_PSK, BraviaCommand.SYSTEM_INFO)))
        repo.bravia(FakeGallery.BRAVIA_PSK, BraviaCommand.STANDBY)
        repo.bravia(FakeGallery.BRAVIA_PSK, BraviaCommand.PICTURE_OFF)
        val bodies = http.requests.map { JSONObject(it.body!!) }
        assertEquals(listOf("getSystemInformation", "setPowerStatus", "setPowerSavingMode"), bodies.map { it.getString("method") })
        assertFalse(bodies[1].getJSONArray("params").getJSONObject(0).getBoolean("status"))
        assertEquals("pictureOff", bodies[2].getJSONArray("params").getJSONObject(0).getString("mode"))
        assertTrue(http.requests.all { it.url.startsWith("http://") && it.url.endsWith("/sony/system") && it.headers["X-Auth-PSK"] == FakeGallery.BRAVIA_PSK })
    }

    @Test
    fun bravia_erreurs() {
        assertEquals(ServerError.AUTH, errorOf { repo.bravia("", BraviaCommand.STANDBY) })
        assertTrue(http.requests.isEmpty())
        assertEquals(ServerError.AUTH, errorOf { repo.bravia("faux", BraviaCommand.STANDBY) })
        http.routes = { HttpResponse(403, "") }
        assertEquals(ServerError.AUTH, errorOf { repo.bravia("x", BraviaCommand.STANDBY) })
        http.routes = { throw IOException("pas de contrôle IP") }
        assertEquals(ServerError.NETWORK, errorOf { repo.bravia("x", BraviaCommand.STANDBY) })
        http.routes = { HttpResponse(500, "") }
        assertEquals(ServerError.NETWORK, errorOf { repo.bravia("x", BraviaCommand.STANDBY) })
    }

    @Test
    fun reponses_json_rpc() {
        assertEquals(1, TvDevicesRepository.parseBravia("""{"result":[{"model":"X"}],"id":1}""").length())
        assertEquals(0, TvDevicesRepository.parseBravia("""{"id":1}""").length())
        assertEquals(ServerError.AUTH, errorOf { TvDevicesRepository.parseBravia("""{"error":[40005,"Display Is Turned off"]}""") })
        assertEquals(ServerError.NOT_FOUND, errorOf { TvDevicesRepository.parseBravia("""{"error":[12,"No Such Method"]}""") })
        assertEquals(ServerError.NETWORK, errorOf { TvDevicesRepository.parseBravia("<html/>") })
        assertEquals("", TvDevicesRepository.modelOf(JSONArray()))
        val body = JSONObject(TvDevicesRepository.braviaBody(BraviaCommand.SYSTEM_INFO))
        assertEquals("1.0", body.getString("version"))
        assertEquals(0, body.getJSONArray("params").length())
    }

    @Test
    fun type_des_appareils_bluetooth() {
        val av = BluetoothClass.Device.Major.AUDIO_VIDEO
        val periph = BluetoothClass.Device.Major.PERIPHERAL
        assertEquals(BtKind.REMOTE, TvDevicesRepository.kindOf("Sony TV Remote", periph, 0x0504))
        assertEquals(BtKind.REMOTE, TvDevicesRepository.kindOf("RMF-TX621E", -1, -1))
        assertEquals(BtKind.KEYBOARD, TvDevicesRepository.kindOf("K380", periph, 0x0540))
        assertEquals(BtKind.GAMEPAD, TvDevicesRepository.kindOf("DualSense Wireless Controller", periph, 0x0508))
        assertEquals(BtKind.GAMEPAD, TvDevicesRepository.kindOf("Xbox Wireless Controller", -1, -1))
        assertEquals(BtKind.AUDIO, TvDevicesRepository.kindOf("WH-1000XM6", av, 0x0418))
        assertEquals(BtKind.AUDIO, TvDevicesRepository.kindOf("Galaxy Buds", -1, -1))
        assertEquals(BtKind.KEYBOARD, TvDevicesRepository.kindOf("Clavier sans fil", -1, -1))
        assertEquals(BtKind.REMOTE, TvDevicesRepository.kindOf("Air mouse", periph, 0x0580))
        assertEquals(BtKind.OTHER, TvDevicesRepository.kindOf("Montre", -1, -1))
    }

    @Test
    fun appareils_appaires_avec_la_permission() {
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        val adapter = (app.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        val remote = ShadowBluetoothDevice.newInstance("00:11:22:33:44:55").also { shadowOf(it).setName("Sony TV Remote") }
        val pad = ShadowBluetoothDevice.newInstance("00:11:22:33:44:66").also { shadowOf(it).setName("DualSense Wireless Controller") }
        shadowOf(adapter).setBondedDevices(setOf(pad, remote))
        assertTrue(repo.bluetoothAllowed())
        val devices = repo.bluetoothDevices()
        assertEquals(listOf(BtKind.REMOTE, BtKind.GAMEPAD), devices.map { it.kind })
        assertTrue(devices.all { it.battery in -1..100 })

        shadowOf(app).denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        assertFalse(repo.bluetoothAllowed())
        assertTrue(repo.bluetoothDevices().isEmpty())
    }

    @Test
    fun sorties_audio_et_recopie() {
        assertEquals(R.string.audio_arc, TvDevicesRepository.audioTypeRes(AudioDeviceInfo.TYPE_HDMI_ARC))
        assertEquals(R.string.audio_earc, TvDevicesRepository.audioTypeRes(AudioDeviceInfo.TYPE_HDMI_EARC))
        assertEquals(R.string.audio_speakers, TvDevicesRepository.audioTypeRes(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertEquals(R.string.audio_bluetooth, TvDevicesRepository.audioTypeRes(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertEquals(R.string.audio_optical, TvDevicesRepository.audioTypeRes(AudioDeviceInfo.TYPE_LINE_DIGITAL))
        assertEquals(R.string.audio_usb, TvDevicesRepository.audioTypeRes(AudioDeviceInfo.TYPE_USB_HEADSET))
        assertEquals(R.string.audio_headphones, TvDevicesRepository.audioTypeRes(AudioDeviceInfo.TYPE_WIRED_HEADPHONES))
        assertEquals(R.string.audio_line, TvDevicesRepository.audioTypeRes(AudioDeviceInfo.TYPE_LINE_ANALOG))
        assertEquals(R.string.audio_hdmi, TvDevicesRepository.audioTypeRes(AudioDeviceInfo.TYPE_HDMI))
        assertNull(TvDevicesRepository.audioTypeRes(AudioDeviceInfo.TYPE_TELEPHONY))
        // Sans sorties simulées, la lecture ne plante pas.
        assertTrue(repo.audioOutputs().all { it.typeRes != 0 })
        repo.currentAudioOutput()

        assertTrue(TvDevicesRepository.isMirroringApp("com.sony.dtv.networkapp.wifidirect", "Screen mirroring"))
        assertTrue(TvDevicesRepository.isMirroringApp("com.ionitech.airscreen", "AirScreen"))
        assertTrue(TvDevicesRepository.isMirroringApp("x.y", "Cast to TV Receiver"))
        assertFalse(TvDevicesRepository.isMirroringApp("au.com.shiftyjelly.pocketcasts", "Pocket Casts"))
        assertFalse(TvDevicesRepository.isMirroringApp("com.netflix.ninja", "Netflix"))
        val icon = android.graphics.drawable.ColorDrawable(0)
        val apps = Fixtures.apps.map { TvApp(it.packageName, it.label, icon, null, true) } +
            TvApp("com.ionitech.airscreen", "AirScreen", icon, null, true) + TvApp(app.packageName, "Lumen mirror", icon, null, true)
        assertEquals(listOf("com.ionitech.airscreen"), TvDevicesRepository.mirroringApps(apps, app.packageName).map { it.packageName })
    }
}
