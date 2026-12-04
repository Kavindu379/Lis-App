package com.lifecare.lis

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

internal fun newlyCompleted(previous: Set<String>, current: Set<String>): Set<String> = current - previous

fun showResultsReadyNotification(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel("results_ready", "Result alerts", NotificationManager.IMPORTANCE_DEFAULT))
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
    val pending = intent?.let { PendingIntent.getActivity(context, 0, it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
    val notification = NotificationCompat.Builder(context, "results_ready")
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle("Life Care update")
        .setContentText("A laboratory report may be ready. Open the app to check.")
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAutoCancel(true).setContentIntent(pending).build()
    manager.notify(0x524553, notification)
}
