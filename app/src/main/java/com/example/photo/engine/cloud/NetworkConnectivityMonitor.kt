package com.example.photo.engine.cloud

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real-time `ConnectivityManager.NetworkCallback` observer tracking whether the device
 * currently has validated Internet access so Cloud Photos immediately hide offline
 * (`isOnline == false`) and auto-resume streaming when Internet turns back on.
 */
class NetworkConnectivityMonitor(context: Context) {

    private val appContext = context.applicationContext ?: context
    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    @Volatile
    private var registered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshConnectivity()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val online = isCapabilitiesValidatedOnline(networkCapabilities)
            _isOnline.value = online || checkCurrentConnectivity()
        }

        override fun onLost(network: Network) {
            refreshConnectivity()
        }

        override fun onUnavailable() {
            _isOnline.value = false
        }
    }

    init {
        start()
    }

    fun start() {
        if (registered) return
        val cm = connectivityManager ?: return
        try {
            cm.registerDefaultNetworkCallback(networkCallback)
            registered = true
        } catch (_: Throwable) {}
        refreshConnectivity()
    }

    fun refreshConnectivity(): Boolean {
        val current = checkCurrentConnectivity()
        _isOnline.value = current
        return current
    }

    private fun checkCurrentConnectivity(): Boolean {
        val cm = connectivityManager ?: return false
        return try {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            isCapabilitiesValidatedOnline(caps)
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        internal fun isCapabilitiesValidatedOnline(caps: NetworkCapabilities?): Boolean {
            if (caps == null) return false
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            return evaluateOnlineSignal(hasInternet = hasInternet, isValidated = isValidated)
        }

        /**
         * Pure JVM-testable helper governing strict Online-Only Cloud visibility:
         * both `NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED` must be present.
         */
        fun evaluateOnlineSignal(hasInternet: Boolean, isValidated: Boolean): Boolean =
            hasInternet && isValidated
    }
}
