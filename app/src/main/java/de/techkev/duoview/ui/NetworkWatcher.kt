package de.techkev.duoview.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import android.util.Log

/** Meldet auf dem Main-Thread, wenn wieder ein (Standard-)Netz verfügbar ist. */
class NetworkWatcher(context: Context, private val onAvailable: () -> Unit) {

    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var callback: ConnectivityManager.NetworkCallback? = null

    fun start() {
        if (callback != null || connectivity == null) return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                main.post(onAvailable)
            }
        }
        try {
            connectivity.registerDefaultNetworkCallback(cb)
            callback = cb
        } catch (e: RuntimeException) {
            Log.w(TAG, "NetworkCallback nicht registrierbar", e)
        }
    }

    fun stop() {
        val cb = callback ?: return
        callback = null
        try {
            connectivity?.unregisterNetworkCallback(cb)
        } catch (e: RuntimeException) {
            Log.w(TAG, "NetworkCallback nicht abmeldbar", e)
        }
    }

    private companion object {
        const val TAG = "DuoView"
    }
}
