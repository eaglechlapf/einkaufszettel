package de.einkaufszettel.app.data

import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import javax.net.SocketFactory

/** Der Server steht im Heimnetz, aber die App darf (noch) nicht darauf zugreifen. */
class LocalNetworkException : IOException("Keine Erlaubnis für den Zugriff auf das Heimnetz")

/**
 * Adressen, die Android zum lokalen Netz zählt, soweit man es ihnen ansieht
 * (https://developer.android.com/privacy-and-security/local-network-definition).
 */
fun isLocalAddress(address: InetAddress): Boolean {
    if (address.isLoopbackAddress || address.isAnyLocalAddress) return false
    if (address.isSiteLocalAddress || address.isLinkLocalAddress || address.isMulticastAddress) return true
    val b = address.address
    return when (address) {
        is Inet4Address -> b[0] == 100.toByte() && (b[1].toInt() and 0xC0) == 64 // 100.64.0.0/10
        is Inet6Address -> (b[0].toInt() and 0xFE) == 0xFC // fc00::/7
        else -> false
    }
}

/**
 * Seit Android 17 laufen Verbindungen ins Heimnetz ohne Erlaubnis einfach in eine Zeitüberschreitung.
 * Diese Sockets fragen vorher [isBlocked] und brechen dann sofort mit [LocalNetworkException] ab. Geprüft
 * wird erst beim Verbinden: Nur dann steht fest, zu welcher Adresse ein Servername gerade führt.
 */
class LocalNetworkSocketFactory(private val isBlocked: (InetAddress) -> Boolean) : SocketFactory() {

    private inner class GuardedSocket : Socket() {
        override fun connect(endpoint: SocketAddress?) = connect(endpoint, 0)

        override fun connect(endpoint: SocketAddress?, timeout: Int) {
            val address = (endpoint as? InetSocketAddress)?.address
            if (address != null && isBlocked(address)) throw LocalNetworkException()
            super.connect(endpoint, timeout)
        }
    }

    override fun createSocket(): Socket = GuardedSocket()

    override fun createSocket(host: String, port: Int): Socket =
        createSocket().apply { connect(InetSocketAddress(host, port)) }

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        createSocket().apply { bind(InetSocketAddress(localHost, localPort)); connect(InetSocketAddress(host, port)) }

    override fun createSocket(host: InetAddress, port: Int): Socket =
        createSocket().apply { connect(InetSocketAddress(host, port)) }

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        createSocket().apply { bind(InetSocketAddress(localAddress, localPort)); connect(InetSocketAddress(address, port)) }
}

/** OkHttp probiert mehrere Adressen und hängt die übrigen Fehler an den ersten an. */
internal fun IOException.isLocalNetworkBlocked(): Boolean =
    this is LocalNetworkException || cause is LocalNetworkException || suppressed.any { it is LocalNetworkException }
