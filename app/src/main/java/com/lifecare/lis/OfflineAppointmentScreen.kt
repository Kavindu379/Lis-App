package com.lifecare.lis

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun offlineTime(value: String): String = try { Instant.parse(value).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd MMM yyyy, h:mm a")) } catch (_: Exception) { value }

@Composable
fun OfflineAppointmentScreen(snapshot: org.json.JSONObject?, account: String, onBack: () -> Unit, onRemove: () -> Unit) {
    var confirmRemove by remember { mutableStateOf(false) }
    BackHandler { onBack() }
    if (confirmRemove) AlertDialog(onDismissRequest = { confirmRemove = false }, title = { Text("Remove saved appointments?") },
        text = { Text("This removes the offline copy for $account from this phone. Your appointments remain with the laboratory.") },
        confirmButton = { TextButton(onClick = { confirmRemove = false; onRemove() }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } })
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TextButton(onClick = onBack) { Text("‹ Back to sign in") }
            InternetIndicator()
            Text("Saved appointments", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Account: $account", style = MaterialTheme.typography.bodyMedium)
            if (snapshot == null) Text("Saved appointments could not be opened. Sign in online to refresh them.")
            else {
                Text("Offline view · Updated ${offlineTime(snapshot.optString("updated"))}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                Text("Information may have changed. Connect and sign in to see the latest details.", style = MaterialTheme.typography.bodySmall)
                val entries = snapshot.optJSONArray("appointments")
                if (entries == null || entries.length() == 0) Text("No appointments were saved.")
                else for (i in 0 until entries.length()) {
                    val item = entries.optJSONObject(i) ?: continue
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(offlineTime(item.optString("date")), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Status: ${item.optString("status")}")
                            if (item.optString("reason").isNotBlank()) Text("Reason: ${item.optString("reason")}")
                            val tests = item.optJSONArray("tests")
                            if (tests != null && tests.length() > 0) Text("Tests: " + (0 until tests.length()).joinToString { tests.optString(it) })
                        }
                    }
                }
                OutlinedButton(onClick = { confirmRemove = true }) { Text("Remove saved appointments") }
            }
        }
    }
}
