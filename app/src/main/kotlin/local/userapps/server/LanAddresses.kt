package local.userapps.server

import java.net.Inet4Address
import java.net.NetworkInterface

fun lanAddresses(): List<String> {
    val found = ArrayList<String>()
    val nets = NetworkInterface.getNetworkInterfaces() ?: return listOf("127.0.0.1")
    for (net in nets) {
        for (addr in net.inetAddresses) {
            val ip = addr.hostAddress
            if (addr is Inet4Address && !addr.isLoopbackAddress && ip != null) found.add(ip)
        }
    }
    return found.ifEmpty { listOf("127.0.0.1") }
}
