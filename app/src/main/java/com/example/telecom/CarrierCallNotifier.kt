package com.example.telecom

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

object CarrierCallNotifier {
    const val CHANNEL_ID = "call360_carrier_calls"
    const val NOTIFICATION_ID = 3601

    const val EXTRA_CALLER_NAME = "extra_caller_name"
    const val EXTRA_CALLER_NUMBER = "extra_caller_number"
    const val EXTRA_FROM_CARRIER_CALL = "extra_from_carrier_call"
    const val EXTRA_AUTO_ANSWER_360 = "extra_auto_answer_360"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Incoming Call 360 Carrier Calls",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Prompts you to answer incoming phone calls with your live 360° camera stream."
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun showIncoming360Prompt(
        context: Context,
        callerName: String,
        phoneNumber: String,
    ) {
        ensureChannel(context)
        val displayCaller = callerName.ifBlank { phoneNumber.ifBlank { "Incoming Caller" } }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_FROM_CARRIER_CALL, true)
            putExtra(EXTRA_CALLER_NAME, displayCaller)
            putExtra(EXTRA_CALLER_NUMBER, phoneNumber)
            putExtra(EXTRA_AUTO_ANSWER_360, false)
        }
        val answerIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_FROM_CARRIER_CALL, true)
            putExtra(EXTRA_CALLER_NAME, displayCaller)
            putExtra(EXTRA_CALLER_NUMBER, phoneNumber)
            putExtra(EXTRA_AUTO_ANSWER_360, true)
        }

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openPending = PendingIntent.getActivity(context, 1001, openIntent, flags)
        val answerPending = PendingIntent.getActivity(context, 1002, answerIntent, flags)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Answer $displayCaller in 360°?")
            .setContentText(
                if (phoneNumber.isNotBlank()) "Carrier call $phoneNumber • Tap to launch live 360° stream"
                else "Incoming carrier call • Tap to launch live 360° stream",
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .setFullScreenIntent(openPending, true)
            .addAction(
                R.drawable.ic_launcher_foreground,
                "Answer in 360°",
                answerPending,
            )
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        runCatching { manager?.notify(NOTIFICATION_ID, notification) }
    }

    fun dismiss(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.cancel(NOTIFICATION_ID)
    }
}
