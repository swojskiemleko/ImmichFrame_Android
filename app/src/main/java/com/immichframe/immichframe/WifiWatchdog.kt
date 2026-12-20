package com.immichframe.immichframe

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Some cheap frames lose their Wi-Fi link (signal stuck at -127 dBm) and never recover.
 * Every 2 minutes this checks the connection; after two failed checks in a row it turns
 * Wi-Fi off and on again, which reconnects to the saved network.
 */
class WifiWatchdog(context: Context) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var failures = 0
    private var running = false

    private val check = object : Runnable {
        override fun run() {
            if (!running) return
            if (isConnected()) {
                failures = 0
            } else {
                failures++
                Log.w(TAG, "No network ($failures)")
                if (failures >= 2) {
                    failures = 0
                    restartWifi()
                }
            }
            handler.postDelayed(this, INTERVAL_MS)
        }
    }

    fun start() {
        if (running) return
        running = true
        // Check soon after start: right after boot this frame often comes up without Wi-Fi.
        handler.postDelayed(check, FIRST_CHECK_MS)
    }

    fun stop() {
        running = false
        handler.removeCallbacks(check)
    }

    @Suppress("DEPRECATION")
    private fun isConnected(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val info = cm.activeNetworkInfo ?: return false
        if (!info.isConnected) return false
        val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return true
        // A link reporting the minimum RSSI is dead even if Android still calls it connected.
        return wifi.connectionInfo?.rssi ?: 0 > -120
    }

    @Suppress("DEPRECATION")
    private fun restartWifi() {
        val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
        Log.w(TAG, "Restarting Wi-Fi")
        try {
            wifi.isWifiEnabled = false
            handler.postDelayed({ wifi.isWifiEnabled = true }, 3000)
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot toggle Wi-Fi on this Android version", e)
        }
    }

    companion object {
        private const val TAG = "WifiWatchdog"
        private const val INTERVAL_MS = 2 * 60 * 1000L
        private const val FIRST_CHECK_MS = 45 * 1000L
    }
}
