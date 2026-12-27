package be.lumen.tv.data

import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import be.lumen.tv.model.HdmiInput
import be.lumen.tv.model.InputState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Entrées HDMI de la TV via le TV Input Framework.
 *
 * - Les ports HDMI sont des TvInputInfo de type TYPE_HDMI sans parent.
 * - Un appareil HDMI-CEC branché apparaît comme un TvInputInfo enfant (parentId = le port) :
 *   son label est le nom OSD annoncé par l'appareil ("PlayStation 5", "XBOX", …).
 * - L'état (allumé / veille / débranché) vient de getInputState().
 * - Bascule : ACTION_VIEW sur l'URI passthrough de l'entrée ; la TV envoie alors
 *   <Set Stream Path> en CEC, ce qui réveille la plupart des consoles.
 */
@Singleton
class InputsRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val tim: TvInputManager? = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager

    private val _inputs = MutableStateFlow<List<HdmiInput>>(emptyList())
    val inputs: StateFlow<List<HdmiInput>> = _inputs

    private val callback = object : TvInputManager.TvInputCallback() {
        override fun onInputStateChanged(inputId: String, state: Int) = refresh()
        override fun onInputAdded(inputId: String) = refresh()
        override fun onInputRemoved(inputId: String) = refresh()
        override fun onInputUpdated(inputId: String) = refresh()
    }

    init {
        tim?.registerCallback(callback, Handler(Looper.getMainLooper()))
        refresh()
    }

    fun refresh() {
        val manager = tim
        if (manager == null) {
            _inputs.value = demoInputs()
            return
        }
        val all: List<TvInputInfo> = runCatching { manager.tvInputList }.getOrDefault(emptyList())
        val ports = all.filter { it.type == TvInputInfo.TYPE_HDMI && it.parentId == null }
        val cecDevices = all.filter { it.type == TvInputInfo.TYPE_HDMI && it.parentId != null }

        if (ports.isEmpty()) {
            // Émulateur ou TV sans TIF exposé : on montre 4 ports fictifs pour pouvoir tester l'UI.
            _inputs.value = demoInputs()
            return
        }

        val list = ports.mapIndexed { index, info ->
            val label = runCatching { info.loadLabel(context)?.toString() }.getOrNull() ?: ""
            val number = Regex("(\\d+)").find(label)?.value?.toIntOrNull()
                ?: Regex("(\\d+)").find(info.id)?.value?.toIntOrNull()
                ?: (index + 1)
            val cec = cecDevices.firstOrNull { it.parentId == info.id }
            val cecName = cec?.let { runCatching { it.loadLabel(context)?.toString() }.getOrNull() }
            val stateInt = runCatching { manager.getInputState(info.id) }.getOrDefault(TvInputManager.INPUT_STATE_DISCONNECTED)
            val state = when (stateInt) {
                TvInputManager.INPUT_STATE_CONNECTED -> InputState.ON
                TvInputManager.INPUT_STATE_CONNECTED_STANDBY -> InputState.STANDBY
                else -> InputState.DISCONNECTED
            }
            HdmiInput(inputId = info.id, portNumber = number, cecDeviceName = cecName, state = state)
        }.sortedBy { it.portNumber }

        _inputs.value = list
    }

    /** Bascule la TV sur l'entrée. Retourne false si aucune app ne gère l'URI passthrough. */
    fun switchTo(input: HdmiInput): Boolean {
        if (input.isDemo) return false
        val uri = TvContract.buildChannelUriForPassthroughInput(input.inputId)
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Aucune activité pour l'entrée ${input.inputId}", e)
            false
        }
    }

    private fun demoInputs(): List<HdmiInput> = (1..4).map { n ->
        HdmiInput(
            inputId = "demo:hdmi$n",
            portNumber = n,
            cecDeviceName = null,
            state = if (n == 1) InputState.ON else InputState.DISCONNECTED,
            isDemo = true,
        )
    }

    private companion object {
        const val TAG = "InputsRepository"
    }
}
