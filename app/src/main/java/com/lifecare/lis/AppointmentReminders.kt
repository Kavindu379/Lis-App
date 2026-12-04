package com.lifecare.lis

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.security.MessageDigest

internal fun reminderDelayMillis(date: String, now: Instant): Long? = try {
    Duration.between(now, Instant.parse(date).minus(Duration.ofHours(24))).toMillis().takeIf { it > 0 }
} catch (_: Exception) { null }

class AppointmentReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return Result.success()
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("appointment_reminders", "Appointment reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val intent = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)
        val pending = intent?.let { PendingIntent.getActivity(applicationContext, 0, it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        val notification = NotificationCompat.Builder(applicationContext, "appointment_reminders")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Life Care reminder")
            .setContentText("You have an upcoming appointment. Open the app for details.")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true).setContentIntent(pending).build()
        manager.notify(id.hashCode(), notification)
        return Result.success()
    }
}

class AppointmentReminders(private val context: Context) {
    private val prefs = context.getSharedPreferences("appointment_reminders", Context.MODE_PRIVATE)
    private val work get() = WorkManager.getInstance(context)
    private fun name(id: String): String = "visit_" + MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }
    fun enabled(id: String) = prefs.contains(name(id))
    fun schedule(id: String, date: String): Boolean {
        val delay = reminderDelayMillis(date, Instant.now()) ?: return false
        if (id.isBlank()) return false
        val job = OneTimeWorkRequestBuilder<AppointmentReminderWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).addTag("patient_appointments").build()
        work.enqueueUniqueWork(name(id), ExistingWorkPolicy.REPLACE, job)
        prefs.edit().putString(name(id), date).apply()
        return true
    }
    fun cancel(id: String) { if (id.isNotBlank()) { work.cancelUniqueWork(name(id)); prefs.edit().remove(name(id)).apply() } }
    fun reconcile(items: List<org.json.JSONObject>) {
        val active = items.filter { it.optString("status") == "SCHEDULED" }.associate { name(it.optString("id")) to it }
        prefs.all.keys.toList().forEach { key ->
            val item = active[key]
            if (item == null) { work.cancelUniqueWork(key); prefs.edit().remove(key).apply() }
            else if (prefs.getString(key, "") != item.optString("appointment_date")) {
                cancel(item.optString("id")); schedule(item.optString("id"), item.optString("appointment_date"))
            }
        }
    }
    fun clear() { work.cancelAllWorkByTag("patient_appointments"); prefs.edit().clear().apply() }
}
