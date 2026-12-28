package be.lumen.tv.data.device

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import be.lumen.tv.R
import be.lumen.tv.data.gallery.ServerError
import be.lumen.tv.data.gallery.ServerException
import be.lumen.tv.data.net.HttpClient
import be.lumen.tv.data.net.HttpRequest
import be.lumen.tv.data.upload.PhoneServer
import be.lumen.tv.model.AudioOutput
import be.lumen.tv.model.BtDevice
import be.lumen.tv.model.BtKind
import be.lumen.tv.model.TvApp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Ce que la TV Bravia peut faire par son contrôle IP. */
enum class BraviaCommand(val method: String, val params: JSONObject?) {
    /** Veille de la TV ; avec Bravia Sync, les appareils HDMI-CEC se mettent aussi en veille. */
    STANDBY("setPowerStatus", JSONObject().put("status", false)),

    /** Image coupée, son gardé (musique, radio). Une touche de la télécommande la rallume. */
    PICTURE_OFF("setPowerSavingMode", JSONObject().put("mode", "pictureOff")),

    /** Test de la clé : le modèle de la TV (demande une clé valide). */
    SYSTEM_INFO("getSystemInformation", null),
}

/**
 * La TV et ses appareils, vus depuis une app (pas d'API système) :
 * - **Contrôle IP Sony Bravia** (REST JSON-RPC sur `/sony/system`, en-tête `X-Auth-PSK`) pour la veille et l'écran
 *   éteint : `HdmiControlManager` (HDMI-CEC) est réservé aux apps système. Allumer un appareil = basculer sur son
 *   entrée (la TV envoie le message CEC qui le réveille).
 * - **Bluetooth** : appareils appairés, connectés ou non, batterie quand Android la donne.
 * - **Sorties audio** de la TV ; **recopie d'écran** : apps réceptrices installées.
 */
@Singleton
class TvDevicesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: HttpClient,
) {

    // ---- Contrôle IP Bravia ----------------------------------------------------------------

    /** Envoie [command] à la TV ; renvoie la réponse JSON (`result`). */
    suspend fun bravia(psk: String, command: BraviaCommand): JSONArray = withContext(Dispatchers.IO) {
        if (psk.isBlank()) throw ServerException(ServerError.AUTH)
        var last: ServerException = ServerException(ServerError.NETWORK)
        for (host in braviaHosts()) {
            try {
                return@withContext braviaCall(host, psk, command)
            } catch (e: ServerException) {
                if (e.error == ServerError.AUTH) throw e
                last = e
            }
        }
        throw last
    }

    private fun braviaHosts(): List<String> = listOfNotNull(PhoneServer.localIpv4(), LOOPBACK).distinct()

    private fun braviaCall(host: String, psk: String, command: BraviaCommand): JSONArray {
        val request = HttpRequest(
            url = "http://$host/sony/system",
            method = "POST",
            headers = mapOf("X-Auth-PSK" to psk.trim()),
            body = braviaBody(command),
        )
        val response = try {
            http.execute(request)
        } catch (e: IOException) {
            throw ServerException(ServerError.NETWORK, e)
        }
        if (response.code == 401 || response.code == 403) throw ServerException(ServerError.AUTH)
        if (!response.ok) throw ServerException(ServerError.NETWORK)
        return parseBravia(response.body)
    }

    // ---- Bluetooth ----------------------------------------------------------------------------

    /** La permission « Appareils à proximité » est nécessaire à partir d'Android 12. */
    fun bluetoothAllowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // vérifiée par bluetoothAllowed()
    fun bluetoothDevices(): List<BtDevice> {
        if (!bluetoothAllowed()) return emptyList()
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return emptyList()
        val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        return bonded.map { device ->
            val name = runCatching { device.name }.getOrNull().orEmpty().ifBlank { device.address }
            val cls = runCatching { device.bluetoothClass }.getOrNull()
            BtDevice(
                name = name,
                address = device.address,
                connected = hidden(device, "isConnected") as? Boolean ?: false,
                battery = (hidden(device, "getBatteryLevel") as? Int)?.takeIf { it in 0..100 } ?: -1,
                kind = kindOf(name, cls?.majorDeviceClass ?: -1, cls?.deviceClass ?: -1),
            )
        }.sortedWith(compareByDescending<BtDevice> { it.connected }.thenBy { it.kind.ordinal }.thenBy { it.name.lowercase() })
    }

    /** `isConnected` et `getBatteryLevel` existent dans BluetoothDevice mais sont cachés : lus par réflexion. */
    private fun hidden(device: BluetoothDevice, method: String): Any? =
        runCatching { BluetoothDevice::class.java.getMethod(method).invoke(device) }.getOrNull()

    // ---- Sorties audio ---------------------------------------------------------------------------

    fun audioOutputs(): List<AudioOutput> {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyList()
        return runCatching { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
            .mapNotNull { info -> audioTypeRes(info.type)?.let { AudioOutput(info.productName?.toString().orEmpty().trim(), it) } }
            .distinctBy { it.typeRes to it.name }
    }

    /** Sortie utilisée pour la musique et les vidéos (Android 13+), sinon null. */
    fun currentAudioOutput(): AudioOutput? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
        val device = runCatching { audio.getAudioDevicesForAttributes(attributes).firstOrNull() }.getOrNull() ?: return null
        return AudioOutput(device.productName?.toString().orEmpty().trim(), audioTypeRes(device.type) ?: return null)
    }

    companion object {
        private const val LOOPBACK = "127.0.0.1"

        // Classes Bluetooth « clavier » (constantes publiques seulement depuis Android 13).
        private const val PERIPHERAL_KEYBOARD = 0x0540
        private const val PERIPHERAL_KEYBOARD_POINTING = 0x05C0
        private val MIRROR_PARTS = listOf("mirror", "airplay", "miracast", "airscreen", "airpin", "letsview", "allcast", "recopie", "duplica", "spiegel")

        internal fun braviaBody(command: BraviaCommand): String = JSONObject()
            .put("method", command.method)
            .put("id", command.ordinal + 1)
            .put("params", JSONArray().apply { command.params?.let { put(it) } })
            .put("version", "1.0")
            .toString()

        /** `{"result":[…]}` ; `{"error":[403,"Forbidden"]}` = mauvaise clé ; autre erreur = commande refusée. */
        internal fun parseBravia(body: String): JSONArray {
            val o = runCatching { JSONObject(body) }.getOrElse { throw ServerException(ServerError.NETWORK, it) }
            o.optJSONArray("error")?.let { error ->
                val code = error.optInt(0)
                throw ServerException(if (code == 401 || code == 403 || code == 40005) ServerError.AUTH else ServerError.NOT_FOUND)
            }
            return o.optJSONArray("result") ?: JSONArray()
        }

        /** Modèle lu dans la réponse de [BraviaCommand.SYSTEM_INFO] (« KD-55AG9 »), vide s'il manque. */
        internal fun modelOf(result: JSONArray): String = result.optJSONObject(0)?.optString("model").orEmpty()

        /** Type d'appareil d'après sa classe Bluetooth et, à défaut, son nom. */
        internal fun kindOf(name: String, major: Int, deviceClass: Int): BtKind {
            val n = name.lowercase()
            return when {
                "remote" in n || "télécommande" in n || n.startsWith("rmf") -> BtKind.REMOTE
                deviceClass == PERIPHERAL_KEYBOARD || deviceClass == PERIPHERAL_KEYBOARD_POINTING -> BtKind.KEYBOARD
                listOf("controller", "gamepad", "dualsense", "dualshock", "xbox", "joy-con", "8bitdo", "manette").any { it in n } -> BtKind.GAMEPAD
                major == BluetoothClass.Device.Major.AUDIO_VIDEO || listOf("buds", "headphone", "speaker", "soundbar", "airpods", "wh-", "wf-").any { it in n } -> BtKind.AUDIO
                "keyboard" in n || "clavier" in n -> BtKind.KEYBOARD
                major == BluetoothClass.Device.Major.PERIPHERAL -> BtKind.REMOTE
                else -> BtKind.OTHER
            }
        }

        @StringRes
        internal fun audioTypeRes(type: Int): Int? = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> R.string.audio_speakers
            AudioDeviceInfo.TYPE_HDMI_ARC -> R.string.audio_arc
            AudioDeviceInfo.TYPE_HDMI_EARC -> R.string.audio_earc
            AudioDeviceInfo.TYPE_HDMI -> R.string.audio_hdmi
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER -> R.string.audio_bluetooth
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> R.string.audio_headphones
            AudioDeviceInfo.TYPE_LINE_DIGITAL -> R.string.audio_optical
            AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_AUX_LINE -> R.string.audio_line
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> R.string.audio_usb
            else -> null
        }

        /** Apps capables de recevoir l'écran d'un téléphone (AirPlay, Miracast, Cast…), d'après leur nom. */
        fun mirroringApps(apps: List<TvApp>, self: String): List<TvApp> = apps.filter { app ->
            app.packageName != self && isMirroringApp(app.packageName, app.label)
        }

        /** « mirror », « AirPlay », « Miracast »… dans le nom ; « cast » seulement comme mot entier (pas « podcast »). */
        internal fun isMirroringApp(packageName: String, label: String): Boolean {
            val words = "$packageName $label".lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
            return words.any { word -> word == "cast" || MIRROR_PARTS.any { it in word } }
        }
    }
}
