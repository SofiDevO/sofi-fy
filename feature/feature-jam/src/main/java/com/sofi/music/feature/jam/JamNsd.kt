package com.sofi.music.feature.jam

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicInteger

/** NSD/mDNS advertise + discover for `_sofi-jam._tcp` on the local network. */
class JamNsd(
    context: Context,
    private val onHostsChanged: (List<DiscoveredHost>) -> Unit,
    private val onDiscoveryError: (String) -> Unit,
) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val main = Handler(Looper.getMainLooper())
    private var advertiseListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var discovering = false
    private val resolved = LinkedHashMap<String, DiscoveredHost>()
    private val resolving = mutableSetOf<String>()

    fun advertise(serviceName: String, port: Int, fingerprint: String, hostName: String) {
        stopAdvertise()
        val info = NsdServiceInfo().apply {
            this.serviceName = serviceName.take(40)
            serviceType = SERVICE_TYPE
            this.port = port
            setAttribute("fp", fingerprint)
            setAttribute("host", hostName)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo?) = Unit
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
                main.post { onDiscoveryError("No se pudo anunciar la Jam por NSD ($errorCode)") }
            }
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo?) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) = Unit
        }
        advertiseListener = listener
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { main.post { onDiscoveryError("NSD no disponible; usa IP:puerto") } }
    }

    fun stopAdvertise() {
        advertiseListener?.let { runCatching { nsd.unregisterService(it) } }
        advertiseListener = null
    }

    fun startDiscovery() {
        stopDiscovery()
        resolved.clear()
        resolving.clear()
        discovering = true
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String?) = Unit
            override fun onServiceFound(service: NsdServiceInfo?) {
                val name = service?.serviceName ?: return
                main.post {
                    if (!discovering || service.serviceType?.trimEnd('.') != SERVICE_TYPE.trimEnd('.')) return@post
                    if (name in resolved || !resolving.add(name)) return@post
                    @Suppress("DEPRECATION")
                    runCatching {
                        nsd.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {
                                main.post {
                                    resolving.remove(name)
                                    onDiscoveryError("No se pudo resolver $name ($errorCode)")
                                }
                            }

                            override fun onServiceResolved(info: NsdServiceInfo?) {
                                main.post {
                                    resolving.remove(name)
                                    if (!discovering || info == null) return@post
                                    val attrs = info.attributes.orEmpty()
                                    val fp = attrs["fp"]?.toString(Charsets.UTF_8)
                                    if (fp.isNullOrBlank()) return@post
                                    val displayName = attrs["host"]?.toString(Charsets.UTF_8)
                                        ?.takeIf { it.isNotBlank() } ?: info.serviceName
                                    val address = info.host?.hostAddress
                                        ?: info.host?.hostName
                                        ?: return@post
                                    val port = info.port
                                    if (port <= 0) return@post
                                    resolved[name] = DiscoveredHost(
                                        serviceName = info.serviceName ?: name,
                                        hostName = displayName,
                                        address = address,
                                        port = port,
                                        fingerprint = fp,
                                    )
                                    onHostsChanged(resolved.values.toList())
                                }
                            }
                        })
                    }.onFailure { onDiscoveryError("NSD no disponible; usa IP:puerto") }
                }
            }

            override fun onServiceLost(service: NsdServiceInfo?) {
                val name = service?.serviceName ?: return
                main.post {
                    resolving.remove(name)
                    resolved.keys.firstOrNull { it == name || it.startsWith("$name (") }?.let {
                        resolved.remove(it)
                        onHostsChanged(resolved.values.toList())
                    }
                }
            }

            override fun onDiscoveryStopped(serviceType: String?) = Unit
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                main.post {
                    discovering = false
                    onDiscoveryError("No se pudo iniciar la búsqueda NSD ($errorCode)")
                }
            }
            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
        }
        discoveryListener = listener
        runCatching { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure {
                discovering = false
                main.post { onDiscoveryError("NSD no disponible; usa IP:puerto") }
            }
    }

    fun stopDiscovery() {
        discovering = false
        discoveryListener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        discoveryListener = null
        resolving.clear()
        if (resolved.isNotEmpty()) {
            resolved.clear()
            onHostsChanged(emptyList())
        }
    }

    companion object {
        const val SERVICE_TYPE = "_sofi-jam._tcp."
        private val nextId = AtomicInteger(1)
        fun nextServiceSuffix(): String = nextId.getAndIncrement().toString()
    }
}
