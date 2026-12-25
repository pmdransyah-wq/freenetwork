package com.freenetwork.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.system.OsConstants
import io.nekohasekai.libbox.*
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface as JavaInterface

private class Strings(private val list: List<String>) : StringIterator {
    private var i = 0
    override fun len() = list.size
    override fun hasNext() = i < list.size
    override fun next() = list[i++]
}

fun StringIterator.toList(): List<String> = buildList { while (hasNext()) add(next()) }
fun RoutePrefixIterator.toList(): List<RoutePrefix> = buildList { while (hasNext()) add(next()) }

/** Penghubung antara sing-box dan Android. */
abstract class LibboxPlatform(private val context: Context) : PlatformInterface {
    private val connectivity by lazy { context.getSystemService(ConnectivityManager::class.java) }
    @Volatile private var underlying: Network? = null
    private var listener: InterfaceUpdateListener? = null
    private var callback: ConnectivityManager.NetworkCallback? = null

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        this.listener = listener
        underlying = connectivity.activeNetwork?.takeIf {
            connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == false
        }
        underlying?.let { report(it) }
        val c = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { underlying = network; report(network) }
            override fun onLost(network: Network) {
                if (underlying == network) { underlying = null; this@LibboxPlatform.listener?.updateDefaultInterface("", -1, false, false) }
            }
        }
        callback = c
        // NetworkRequest bawaan sudah mengecualikan jaringan VPN
        connectivity.requestNetwork(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), c)
    }

    private fun report(network: Network) {
        for (attempt in 0 until 10) {
            val name = connectivity.getLinkProperties(network)?.interfaceName
            val index = name?.let { runCatching { JavaInterface.getByName(it).index }.getOrNull() }
            if (name != null && index != null) {
                listener?.updateDefaultInterface(name, index, false, false)
                return
            }
            Thread.sleep(100)
        }
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        callback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        callback = null
        this.listener = null
    }

    override fun getInterfaces(): NetworkInterfaceIterator {
        val system = JavaInterface.getNetworkInterfaces().toList()
        val result = connectivity.allNetworks.mapNotNull { network ->
            val link = connectivity.getLinkProperties(network) ?: return@mapNotNull null
            val caps = connectivity.getNetworkCapabilities(network) ?: return@mapNotNull null
            val device = system.find { it.name == link.interfaceName } ?: return@mapNotNull null
            io.nekohasekai.libbox.NetworkInterface().apply {
                name = device.name
                index = device.index
                runCatching { mtu = device.mtu }
                dnsServer = Strings(link.dnsServers.mapNotNull { it.hostAddress })
                gateway = Strings(link.routes.filter { it.destination.prefixLength == 0 }.mapNotNull { it.gateway?.hostAddress })
                type = when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Libbox.InterfaceTypeWIFI
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Libbox.InterfaceTypeCellular
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Libbox.InterfaceTypeEthernet
                    else -> Libbox.InterfaceTypeOther
                }
                addresses = Strings(device.interfaceAddresses.map {
                    val a = it.address
                    val text = if (a is Inet6Address) InetAddress.getByAddress(a.address).hostAddress else a.hostAddress
                    "$text/${it.networkPrefixLength}"
                })
                var f = OsConstants.IFF_UP or OsConstants.IFF_RUNNING
                if (device.isLoopback) f = f or OsConstants.IFF_LOOPBACK
                if (device.isPointToPoint) f = f or OsConstants.IFF_POINTOPOINT
                if (device.supportsMulticast()) f = f or OsConstants.IFF_MULTICAST
                flags = f
                metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            }
        }
        return object : NetworkInterfaceIterator {
            private val it = result.iterator()
            override fun hasNext() = it.hasNext()
            override fun next() = it.next()
        }
    }

    override fun localDNSTransport(): LocalDNSTransport = object : LocalDNSTransport {
        override fun raw() = false
        override fun exchange(ctx: ExchangeContext, message: ByteArray) = error("tidak didukung")
        override fun lookup(ctx: ExchangeContext, network: String, domain: String) {
            val found = try {
                underlying?.getAllByName(domain) ?: InetAddress.getAllByName(domain)
            } catch (e: java.net.UnknownHostException) {
                ctx.errorCode(3) // NXDOMAIN
                return
            }
            val wanted = found.filter {
                (!network.endsWith("4") || it !is Inet6Address) && (!network.endsWith("6") || it is Inet6Address)
            }
            ctx.success(wanted.mapNotNull { it.hostAddress }.joinToString("\n"))
        }
    }

    override fun usePlatformAutoDetectInterfaceControl() = true
    override fun underAppStore() = false
    override fun findConnectionOwner(ipProtocol: Int, sourceAddress: String, sourcePort: Int,
        destinationAddress: String, destinationPort: Int): ConnectionOwner = error("tidak didukung")
    override fun underNetworkExtension() = false
    override fun includeAllNetworks() = false
    override fun readWIFIState(): WIFIState? = null
    override fun clearDNSCache() {}
    override fun sendNotification(notification: io.nekohasekai.libbox.Notification) {}
    override fun cancelNotification(identifier: String, typeID: Int) {}
    override fun startNeighborMonitor(listener: NeighborUpdateListener) {}
    override fun closeNeighborMonitor(listener: NeighborUpdateListener) {}
    override fun registerMyInterface(name: String) {}
    override fun usePlatformShell() = false
    override fun checkPlatformShell(): Unit = error("tidak didukung")
    override fun openShellSession(user: PlatformUser, command: String, environ: StringIterator,
        term: String, rows: Int, cols: Int): ShellSession = error("tidak didukung")
    override fun lookupUser(username: String): PlatformUser = error("tidak didukung")
    override fun lookupSFTPServer(): String = error("tidak didukung")
    override fun readSystemSSHHostKey(): String = error("tidak didukung")
    override fun tailscaleHostname() = "android"
    override fun usePlatformBridge() = false
    override fun createBridge(options: BridgeOptions): BridgeSession = error("tidak didukung")
}
