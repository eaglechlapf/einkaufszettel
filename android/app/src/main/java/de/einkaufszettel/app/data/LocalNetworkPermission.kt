package de.einkaufszettel.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.RouteInfo
import android.os.Build
import java.net.InetAddress

/** Die Erlaubnis «Geräte in der Nähe», die Android ab Version 17 für das Heimnetz verlangt. */
object LocalNetworkPermission {
    @SuppressLint("InlinedApi")
    const val NAME = Manifest.permission.ACCESS_LOCAL_NETWORK

    fun isMissing(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
            context.checkSelfPermission(NAME) != PackageManager.PERMISSION_GRANTED

    /** Würde Android eine Verbindung zu [address] im jetzigen Netz sperren? */
    fun isBlocked(context: Context, address: InetAddress): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN || !isMissing(context)) return false
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val routes = cm.getLinkProperties(network)?.routes.orEmpty().filter { it.matches(address) }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            // Durch ein VPN (z. B. WireGuard nach Hause) ist der Zugriff frei. Gesperrt ist nur, was daran vorbeigeht.
            val route = routes.maxByOrNull { it.destination.prefixLength }
            return route?.type != RouteInfo.RTN_UNICAST && isLocalAddress(address)
        }
        // Über Mobilfunk gilt die Sperre nicht, dort ist das Heimnetz ohnehin nicht erreichbar
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        ) return false
        // Direkt erreichbar heisst lokal, auch wenn die Adresse öffentlich aussieht (IPv6 im Heimnetz)
        return isLocalAddress(address) ||
            (!address.isLoopbackAddress && routes.any { !it.hasGateway() && !it.isDefaultRoute })
    }
}
