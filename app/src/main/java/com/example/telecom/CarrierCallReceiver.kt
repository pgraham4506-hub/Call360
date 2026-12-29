package com.example.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.TelephonyManager
import com.example.data.SphereCastPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class CarrierCallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                @Suppress("DEPRECATION")
                val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER).orEmpty()
                val pendingResult = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val prefs = SphereCastPreferences(appContext).settings.first()
                        if (prefs.carrierInterceptEnabled && (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || incomingNumber.isNotBlank())) {
                            CarrierCallNotifier.showIncoming360Prompt(
                                context = appContext,
                                callerName = incomingNumber.ifBlank { "Carrier Caller" },
                                phoneNumber = incomingNumber,
                            )
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            TelephonyManager.EXTRA_STATE_IDLE -> {
                CarrierCallNotifier.dismiss(context)
            }
        }
    }
}
