package com.lifecare.lis

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun JSONObject.passText(key: String): String = if (isNull(key)) "" else optString(key, "")
private fun passDate(value: String): String = try { Instant.parse(value).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd MMM yyyy, h:mm a")) } catch (_: Exception) { value }

@Composable
fun CheckInPass(appointment: JSONObject) {
    var revealQr by remember(appointment) { mutableStateOf(false) }
    val qrData = appointment.passText("qrCodeDataUrl")
    val qr = remember(qrData, revealQr) {
        if (!revealQr || !qrData.startsWith("data:image/png;base64,") || qrData.length > 1_000_000) null
        else try {
            val bytes = Base64.decode(qrData.substringAfter(','), Base64.DEFAULT)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth !in 1..1024 || bounds.outHeight !in 1..1024) null
            else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) { null }
    }
    Text("Show these appointment details to reception when you arrive.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PortalLogo(50.dp)
                Column {
                    Text("LIFE CARE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text("Appointment pass", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            HorizontalDivider()
            PassDetail("Appointment", passDate(appointment.passText("appointment_date")))
            PassDetail("Status", appointment.passText("status").lowercase().replaceFirstChar { it.uppercase() })
            if (appointment.passText("patient_name").isNotBlank()) PassDetail("Patient", appointment.passText("patient_name"))
            if (appointment.passText("patient_code").isNotBlank()) PassDetail("Patient number", appointment.passText("patient_code"))
            if (appointment.passText("id").isNotBlank()) PassDetail("Appointment ID", appointment.passText("id"))
            if (appointment.passText("barcode").isNotBlank()) PassDetail("Sample barcode", appointment.passText("barcode"))
        }
    }
    Text("This pass does not check you in automatically. Reception will confirm your appointment.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (qrData.isNotBlank()) {
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Receipt QR code", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("This code may include your name, tests and billing details. Show it only to trusted reception staff.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                if (!revealQr) OutlinedButton(onClick = { revealQr = true }) { Text("Show receipt QR") }
                else if (qr == null) Text("The receipt QR could not be displayed. Show the appointment details above instead.", style = MaterialTheme.typography.bodySmall)
                else {
                    Image(qr, contentDescription = "Appointment receipt QR code", modifier = Modifier.size(230.dp).background(Color.White).padding(8.dp))
                    TextButton(onClick = { revealQr = false }) { Text("Hide QR") }
                }
            }
        }
    }
}

@Composable private fun PassDetail(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.ifBlank { "Not available" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
}
