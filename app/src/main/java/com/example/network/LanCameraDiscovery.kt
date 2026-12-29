package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.NetworkInterface

data class DiscoveredCamera(
    val serviceName: String,
    val serviceType: String,
    val host: String,
    val port: Int,
)

/**
 * Real Android NsdManager mDNS/DNS-SD discovery for 360° cameras on the local Wi-Fi network.
 */
class LanCameraDiscovery(private val context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _discovered = MutableStateFlow<List<DiscoveredCamera>>(emptyList())
    val discovered: StateFlow<List<DiscoveredCamera>> = _discovered.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _statusText = MutableStateFlow("Ready to scan local Wi-Fi")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val activeListeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val targetServices = listOf("_osc._tcp.", "_http._tcp.", "_rtsp._tcp.")

    fun getLocalWlanInfo(): Pair<Boolean, String> {
        val network = connectivityManager?.activeNetwork
        val caps = connectivityManager?.getNetworkCapabilities(network)
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val ip = findLocalIpv4() ?: "No LAN IP"
        return isWifi to ip
    }

    private fun findLocalIpv4(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses) {
                    val host = addr.hostAddress ?: continue
                    if (!addr.isLoopbackAddress && host.indexOf(':') < 0) {
                        return host
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun startScan() {
        stopScan()
        val manager = nsdManager ?: run {
            _statusText.value = "Network discovery unavailable on this device"
            return
        }
        _discovered.value = emptyList()
        _isScanning.value = true
        _statusText.value = "Scanning mDNS (_osc, _http, _rtsp)..."

        targetServices.forEach { serviceType ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    _statusText.value = "Discovery error ($errorCode) on $serviceType"
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onDiscoveryStopped(serviceType: String) {}

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    runCatching {
                        manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = resolved.host?.hostAddress ?: return
                                val entry = DiscoveredCamera(
                                    serviceName = resolved.serviceName,
                                    serviceType = resolved.serviceType,
                                    host = host,
                                    port = resolved.port,
                                )
                                val current = _discovered.value
                                if (current.none { it.host == entry.host && it.port == entry.port }) {
                                    _discovered.value = current + entry
                                    _statusText.value = "Found ${_discovered.value.size} LAN device(s)"
                                }
                            }
                        })
                    }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    _discovered.value = _discovered.value.filterNot { it.serviceName == serviceInfo.serviceName }
                }
            }
            runCatching {
                manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                activeListeners.add(listener)
            }.onFailure {
                _statusText.value = "Could not start scan: ${it.message ?: "WLAN restricted"}"
            }
        }
    }

    fun stopScan() {
        val manager = nsdManager
        activeListeners.forEach { listener ->
            runCatching { manager?.stopServiceDiscovery(listener) }
        }
        activeListeners.clear()
        _isScanning.value = false
        if (_discovered.value.isEmpty()) {
            _statusText.value = "Scan idle — tap Scan WLAN or enter IP manually"
        }
    }
}
