package com.example.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.annotation.RequiresApi
import com.example.data.CallRecordEntity
import com.example.data.SphereCastDatabase
import com.example.data.SphereCastPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@RequiresApi(Build.VERSION_CODES.Q)
class SphereCastCallScreeningService : CallScreeningService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSilenceCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
        respondToCall(callDetails, response)

        val isIncoming = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            callDetails.callDirection == Call.Details.DIRECTION_INCOMING
        } else {
            true
        }
        if (!isIncoming) return

        val phoneNumber = callDetails.handle?.schemeSpecificPart.orEmpty()
        val callerName = callDetails.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: phoneNumber.ifBlank { "Carrier Caller" }

        val appContext = applicationContext
        serviceScope.launch {
            val prefs = SphereCastPreferences(appContext).settings.first()
            if (!prefs.carrierInterceptEnabled) return@launch

            CarrierCallNotifier.showIncoming360Prompt(
                context = appContext,
                callerName = callerName,
                phoneNumber = phoneNumber,
            )

            runCatching {
                SphereCastDatabase.getInstance(appContext).dao().insertCallRecord(
                    CallRecordEntity(
                        contactName = callerName,
                        phoneNumber = phoneNumber,
                        callType = "INCOMING_360",
                        durationSec = 0,
                        cameraLabel = "Carrier Intercept",
                        resolutionLabel = "${prefs.preferredResolution} • ${prefs.preferredFps}fps",
                        isEncrypted = true,
                        note = "Detected via native CallScreeningService",
                    ),
                )
            }
        }
    }
}
