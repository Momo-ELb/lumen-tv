package be.lumen.tv.data

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.StatFs
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class NetworkKind { WIFI, ETHERNET, OTHER, NONE }

/** Stockage et mémoire libres, pour le widget « Système ». */
data class SystemStats(val freeStorageBytes: Long, val totalStorageBytes: Long, val freeMemoryBytes: Long)

/** État de l'appareil pour la capsule d'état et les widgets : réseau, stockage, mémoire. */
@Singleton
class DeviceStatusRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _network = MutableStateFlow(NetworkKind.NONE)
    val network: StateFlow<NetworkKind> = _network

    /** Internet joignable (réseau validé par Android), pour le widget Réseau. */
    private val _internet = MutableStateFlow(false)
    val internet: StateFlow<Boolean> = _internet

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            _network.value = kindOf(caps)
            _internet.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }

        override fun onLost(network: Network) {
            _network.value = NetworkKind.NONE
            _internet.value = false
        }
    }

    init {
        connectivity?.let { cm ->
            runCatching { cm.registerDefaultNetworkCallback(callback) }
            val caps = cm.activeNetwork?.let(cm::getNetworkCapabilities)
            _network.value = caps?.let(::kindOf) ?: NetworkKind.NONE
            _internet.value = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        }
    }

    private fun kindOf(caps: NetworkCapabilities): NetworkKind = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkKind.ETHERNET
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkKind.WIFI
        else -> NetworkKind.OTHER
    }

    fun systemStats(): SystemStats {
        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val memory = ActivityManager.MemoryInfo().also {
            (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.getMemoryInfo(it)
        }
        return SystemStats(
            freeStorageBytes = stat?.availableBytes ?: 0L,
            totalStorageBytes = stat?.totalBytes ?: 0L,
            freeMemoryBytes = memory.availMem,
        )
    }
}
