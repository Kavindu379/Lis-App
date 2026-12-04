package com.lifecare.lis

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private data class StaffTab(val label: String, val endpoint: String, val arrayKey: String? = null)
private fun staffItems(array: JSONArray): List<JSONObject> = (0 until array.length()).map { array.getJSONObject(it) }
private fun JSONObject.field(key: String): String = if (isNull(key)) "" else optString(key, "")

@Composable
fun StaffScreen(api: PatientApi, token: String?, role: String, onExit: () -> Unit) {
    val tabs = when (role) {
        "RECEPTIONIST" -> listOf(StaffTab("Appointments", "appointments/all"), StaffTab("Patients", "users", "users"))
        "TECHNICIAN" -> listOf(StaffTab("Samples", "samples", "samples"), StaffTab("Appointments", "appointments/all"))
        else -> listOf(StaffTab("Appointments", "appointments/all"), StaffTab("Users", "users", "users"), StaffTab("Tests", "tests", "tests"), StaffTab("Samples", "samples", "samples"))
    }
    val title = when (role) { "RECEPTIONIST" -> "Reception"; "TECHNICIAN" -> "Technician"; else -> "Administrator" }
    var selected by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf<JSONObject?>(null) }
    val scope = rememberCoroutineScope()
    fun load() {
        if (busy) return
        busy = true; error = ""; notice = ""; items = emptyList()
        scope.launch {
            try {
                val tab = tabs[selected]
                items = if (token == null) demoRecords(tab.label) else {
                    val response = api.request(tab.endpoint, token = token)
                    val array = if (tab.arrayKey == null) JSONArray(response) else JSONObject(response).getJSONArray(tab.arrayKey)
                    staffItems(array).let { all -> if (tab.label == "Patients") all.filter { it.field("role") == "PATIENT" } else all }
                }
            } catch (e: ApiException) { if (e.status == 401) onExit() else error = e.message ?: "Unable to load data." }
            catch (_: Exception) { error = "Unable to read the server response." }
            finally { busy = false }
        }
    }
    LaunchedEffect(selected) { load() }
    BackHandler { if (confirmation != null) confirmation = null else onExit() }
    if (confirmation != null) {
        val record = confirmation!!
        AlertDialog(onDismissRequest = { confirmation = null }, title = { Text("Confirm check-in") }, text = { Text("Check in ${record.field("patient_name")} and create a sample barcode?") },
            confirmButton = { TextButton(onClick = {
                confirmation = null
                if (token == null) { notice = "Demo check-in only; no data was sent." }
                else {
                    val id = record.field("id")
                    if (!id.matches(Regex("[A-Za-z0-9_-]+"))) error = "Invalid appointment identifier."
                    else {
                        busy = true; error = ""
                        scope.launch {
                            try { val response = JSONObject(api.request("appointments/$id/check-in", "POST", token)); notice = "Checked in. Barcode: ${response.field("barcode")}" }
                            catch (e: ApiException) { if (e.status == 401) onExit() else error = e.message ?: "Check-in failed." }
                            catch (_: Exception) { error = "Unable to check in." }
                            finally { busy = false }
                        }
                    }
                }
            }) { Text("Check in") } }, dismissButton = { TextButton(onClick = { confirmation = null }) { Text("Cancel") } })
    }
    Scaffold(topBar = {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column {
                    Text(if (token == null) "$title · DEMO" else "$title workspace", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    InternetIndicator()
                }
                TextButton(enabled = !busy, onClick = {
                    if (token == null) onExit() else {
                        busy = true
                        scope.launch { try { api.logout(token) } catch (_: Exception) {} finally { onExit() } }
                    }
                }) { Text(if (token == null) "Exit demo" else "Sign out") }
            }
        }
    }, bottomBar = {
        NavigationBar {
            tabs.forEachIndexed { index, tab -> NavigationBarItem(selected = selected == index, onClick = { if (!busy) { selected = index; search = "" } }, icon = { Text(tab.label.take(1)) }, label = { Text(tab.label) }) }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (token == null) Text("Fictional records only. Demo actions do not affect the laboratory.", style = MaterialTheme.typography.bodySmall)
            Text(tabs[selected].label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(search, { search = it }, label = { Text("Search") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedButton(enabled = !busy, onClick = { load() }) { Text("Refresh") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.primary)
            val filtered = items.filter { item -> listOf("name", "firstName", "lastName", "patient_name", "email", "barcode", "code", "status").any { item.field(it).contains(search.trim(), ignoreCase = true) } }
            if (!busy && filtered.isEmpty()) Text("No records to show.")
            filtered.forEach { item ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val name = item.field("patient_name").ifBlank { item.field("name") }.ifBlank { listOf(item.field("firstName"), item.field("lastName")).joinToString(" ").trim() }.ifBlank { "Record" }
                        Text(name, fontWeight = FontWeight.Bold)
                        listOf("email" to "Email", "role" to "Role", "appointment_date" to "Appointment", "status" to "Status", "barcode" to "Barcode", "reason" to "Reason", "code" to "Code", "price" to "Price", "payment_status" to "Payment").forEach { (key, label) -> if (item.field(key).isNotBlank()) Text("$label: ${item.field(key)}") }
                        if (role == "RECEPTIONIST" && tabs[selected].label == "Appointments" && item.field("status") == "SCHEDULED" && item.field("sample_status") in listOf("", "PENDING")) {
                            Button(enabled = !busy, onClick = { confirmation = item }) { Text("Check in") }
                        }
                    }
                }
            }
            Text("Additional staff actions are still being developed.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun demoRecords(section: String): List<JSONObject> = when (section) {
    "Appointments" -> listOf(JSONObject().put("id", "demo-1").put("patient_name", "Sample Patient").put("appointment_date", "Example appointment").put("reason", "Sample visit").put("status", "SCHEDULED").put("sample_status", "PENDING"))
    "Samples" -> listOf(JSONObject().put("patient_name", "Sample Patient").put("barcode", "EXAMPLE-001").put("status", "COLLECTED"))
    "Patients", "Users" -> listOf(JSONObject().put("firstName", "Sample").put("lastName", "Patient").put("email", "patient@example.invalid").put("role", "PATIENT"))
    else -> listOf(JSONObject().put("name", "Sample blood test").put("code", "EXAMPLE").put("price", "0.00"))
}
