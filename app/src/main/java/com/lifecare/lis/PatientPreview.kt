package com.lifecare.lis

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private enum class PatientSection(val label: String) { Results("Results"), Appointments("Appointments"), Profile("Profile") }
private data class DemoAppointment(val date: LocalDateTime, val reason: String, val tests: List<String>, val cancelled: Boolean = false)
private val sampleTests = listOf("Full blood count", "Blood glucose", "Lipid profile")
private val dateFormat = DateTimeFormatter.ofPattern("dd MMM yyyy, h:mm a")

@Composable
fun PatientPreview(onExit: () -> Unit) {
    var selected by remember { mutableStateOf(PatientSection.Results) }
    var screen by remember { mutableStateOf("") }
    var appointments by remember { mutableStateOf(listOf<DemoAppointment>()) }
    var name by remember { mutableStateOf("Sample Patient") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var emergency by remember { mutableStateOf("") }
    var allergies by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var district by remember { mutableStateOf("") }
    var bloodGroup by remember { mutableStateOf("") }
    var medicalNotes by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    BackHandler(enabled = screen.isNotEmpty()) { screen = "" }
    Scaffold(topBar = {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    PortalLogo(40.dp)
                    Text("DEMO", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onExit) { Text("Exit demo") }
            }
        }
    }, bottomBar = {
        NavigationBar {
            PatientSection.entries.forEach { section ->
                NavigationBarItem(selected = selected == section, onClick = { selected = section; screen = ""; message = "" },
                    icon = { Text(section.label.take(1)) }, label = { Text(section.label) })
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Sample data only. Changes are temporary and are not sent to the laboratory.", style = MaterialTheme.typography.bodySmall)
            if (screen.isNotEmpty()) TextButton(onClick = { screen = "" }) { Text("‹ Back to ${selected.label}") }
            if (message.isNotEmpty() && screen.isEmpty()) Text(message, color = MaterialTheme.colorScheme.primary)
            when (selected) {
                PatientSection.Results -> if (screen == "report") {
                    Heading("Sample report", "Example values for testing the layout only.")
                    PortalCard {
                        Text("Full blood count", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Sample report · Completed")
                        HorizontalDivider()
                        ResultRow("Haemoglobin", "13.5 g/dL", "12.0–16.0")
                        ResultRow("White blood cells", "7.2 ×10⁹/L", "4.0–11.0")
                        Text("Example values are fictional and must not be used for medical decisions.", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Heading("Laboratory results", "View your completed reports.")
                    PortalCard {
                        Text("Sample: Full blood count", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Completed · Example report")
                        Button(onClick = { screen = "report" }) { Text("View sample report") }
                    }
                }
                PatientSection.Appointments -> if (screen == "book") {
                    BookingForm(onCancel = { screen = "" }, onBook = {
                        appointments = appointments + it
                        message = "Sample appointment added for this demo session."
                        screen = ""
                    })
                } else {
                    Heading("My appointments", "Review or schedule your laboratory visits.")
                    Button(onClick = { message = ""; screen = "book" }, modifier = Modifier.fillMaxWidth()) { Text("Book a sample appointment") }
                    if (appointments.isEmpty()) PortalCard { Text("No demo appointments yet. Book one to try the flow.") }
                    appointments.forEachIndexed { index, appointment ->
                        PortalCard {
                            Text(appointment.date.format(dateFormat), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(if (appointment.cancelled) "Cancelled · Demo" else "Scheduled · Demo", color = MaterialTheme.colorScheme.primary)
                            Text("Reason: ${appointment.reason}")
                            Text("Tests: ${appointment.tests.joinToString()}")
                            if (!appointment.cancelled) {
                                var confirm by remember { mutableStateOf(false) }
                                if (confirm) {
                                    Text("Cancel this sample appointment?")
                                    Row {
                                        TextButton(onClick = { appointments = appointments.toMutableList().also { it[index] = appointment.copy(cancelled = true) }; confirm = false }) { Text("Yes, cancel") }
                                        TextButton(onClick = { confirm = false }) { Text("Keep appointment") }
                                    }
                                } else TextButton(onClick = { confirm = true }) { Text("Cancel appointment") }
                            }
                        }
                    }
                }
                PatientSection.Profile -> {
                    Heading("Patient profile", "Edit sample details for this demo session.")
                    PortalCard {
                        DemoField("Name", name, { name = it })
                        DemoField("Phone", phone, { phone = it }, KeyboardType.Phone)
                        DemoField("Emergency contact", emergency, { emergency = it }, KeyboardType.Phone)
                        DemoField("Address", address, { address = it })
                        DemoField("City", city, { city = it })
                        DemoField("District", district, { district = it })
                        DemoField("Blood group", bloodGroup, { bloodGroup = it })
                        DemoField("Allergies", allergies, { allergies = it })
                        DemoField("Medical notes", medicalNotes, { medicalNotes = it })
                        Button(onClick = { message = if (name.isBlank()) "Please enter a name." else "Sample profile updated for this demo session." }) { Text("Save sample profile") }
                        Text("Please use fictional information in this demo.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun BookingForm(onCancel: () -> Unit, onBook: (DemoAppointment) -> Unit) {
    val context = LocalContext.current
    var date by remember { mutableStateOf<LocalDate?>(null) }
    var time by remember { mutableStateOf<LocalTime?>(null) }
    var reason by remember { mutableStateOf("") }
    var tests by remember { mutableStateOf(setOf<String>()) }
    var error by remember { mutableStateOf("") }
    Heading("Book an appointment", "Try the booking form with sample tests.")
    PortalCard {
        OutlinedButton(onClick = {
            val initial = date ?: LocalDate.now()
            DatePickerDialog(context, { _, year, month, day -> date = LocalDate.of(year, month + 1, day) }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
        }, modifier = Modifier.fillMaxWidth()) { Text(date?.toString() ?: "Choose date") }
        OutlinedButton(onClick = {
            val initial = time ?: LocalTime.now()
            TimePickerDialog(context, { _, hour, minute -> time = LocalTime.of(hour, minute) }, initial.hour, initial.minute, false).show()
        }, modifier = Modifier.fillMaxWidth()) { Text(time?.toString() ?: "Choose time") }
        DemoField("Reason for visit", reason, { reason = it })
        Text("Select sample tests", fontWeight = FontWeight.SemiBold)
        sampleTests.forEach { test ->
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(checked = test in tests, onCheckedChange = { checked -> tests = if (checked) tests + test else tests - test })
                Text(test)
            }
        }
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
        Button(onClick = {
            val chosenDate = date
            val chosenTime = time
            error = when {
                chosenDate == null || chosenTime == null -> "Choose a date and time."
                LocalDateTime.of(chosenDate, chosenTime).isBefore(LocalDateTime.now()) -> "Choose a future date and time."
                reason.isBlank() -> "Enter a reason for your visit."
                tests.isEmpty() -> "Select at least one test."
                else -> ""
            }
            if (error.isEmpty() && chosenDate != null && chosenTime != null) onBook(DemoAppointment(LocalDateTime.of(chosenDate, chosenTime), reason.trim(), tests.toList()))
        }, modifier = Modifier.fillMaxWidth()) { Text("Add sample appointment") }
        TextButton(onClick = onCancel) { Text("Discard") }
    }
}

@Composable private fun Heading(title: String, subtitle: String) {
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable private fun PortalCard(content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}
@Composable private fun DemoField(label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), shape = RoundedCornerShape(16.dp))
}
@Composable private fun ResultRow(label: String, value: String, range: String) {
    Column { Text(label, fontWeight = FontWeight.SemiBold); Text(value); Text("Reference: $range", style = MaterialTheme.typography.bodySmall) }
}
