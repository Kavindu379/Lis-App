package com.lifecare.lis

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key, "")
private fun formatDate(value: String): String = try { java.time.Instant.parse(value).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd MMM yyyy, h:mm a")) } catch (_: Exception) { value }

@Composable
fun LivePatientScreen(api: PatientApi, token: String, offline: OfflineAppointments, onExit: () -> Unit) {
    var section by remember { mutableStateOf("Appointments") }
    var page by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var appointments by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var results by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var reportAppointmentId by rememberSaveable { mutableStateOf("") }
    var pendingReportId by rememberSaveable { mutableStateOf("") }
    var catalog by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var profile by remember { mutableStateOf<JSONObject?>(null) }
    var passAppointment by remember { mutableStateOf<JSONObject?>(null) }
    var loadedAppointments by remember { mutableStateOf(false) }
    var pendingBookingCheck by remember { mutableStateOf(false) }
    var profileDirty by remember { mutableStateOf(false) }
    var discardTarget by remember { mutableStateOf<String?>(null) }
    var showSignOut by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val reminders = remember { AppointmentReminders(context) }
    var reminderRevision by remember { mutableIntStateOf(0) }
    var pendingReminder by remember { mutableStateOf<Pair<String, String>?>(null) }
    var resultAlertsEnabled by remember { mutableStateOf(false) }
    var resultBaseline by remember { mutableStateOf<Set<String>?>(null) }
    var resultAlertStatus by remember { mutableStateOf("") }
    val lifecycleOwner = context as? LifecycleOwner
    var appVisible by remember(lifecycleOwner) { mutableStateOf(lifecycleOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ -> appVisible = lifecycleOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    val resultPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && NotificationManagerCompat.from(context).areNotificationsEnabled()) { resultBaseline = null; resultAlertsEnabled = true; resultAlertStatus = "Checking for new reports while the app is open." }
        else resultAlertStatus = "Allow notifications in phone settings to receive alerts."
    }
    LaunchedEffect(resultAlertsEnabled, appVisible, token) {
        if (resultAlertsEnabled && appVisible) {
            while (true) {
                try {
                    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                        resultAlertsEnabled = false; resultAlertStatus = "Notifications are turned off in phone settings."; break
                    }
                    val current = api.appointments(token).objects().filter { it.text("status") == "COMPLETED" }.map { it.text("id") }.filter { it.isNotBlank() }.toSet()
                    currentCoroutineContext().ensureActive()
                    val previous = resultBaseline
                    if (previous != null && newlyCompleted(previous, current).isNotEmpty()) showResultsReadyNotification(context)
                    resultBaseline = current
                    resultAlertStatus = "Checking for new reports while the app is open."
                } catch (e: CancellationException) { throw e }
                catch (e: ApiException) {
                    if (e.status == 401) { resultAlertsEnabled = false; resultAlertStatus = "Session expired. Sign in again to check for reports."; break }
                    resultAlertStatus = "Couldn’t check for reports. The app will try again while open."
                } catch (_: Exception) { resultAlertStatus = "Couldn’t check for reports. The app will try again while open." }
                delay(5 * 60 * 1000L)
            }
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val pending = pendingReminder
        if (granted && pending != null) {
            notice = if (reminders.schedule(pending.first, pending.second)) "Reminder set for about 24 hours before your appointment." else "Reminders need an appointment more than 24 hours away."
            reminderRevision++
        } else if (!granted) error = "Allow notifications in phone settings to receive reminders."
        pendingReminder = null
    }
    fun syncAppointments(items: List<JSONObject>) {
        reminders.reconcile(items)
        reminderRevision++
        try { offline.save(items) } catch (_: Exception) { notice = "Appointments loaded, but the offline copy could not be updated on this phone." }
    }
    val scope = rememberCoroutineScope()
    fun perform(action: suspend () -> Unit) {
        if (busy) return
        busy = true; error = ""; notice = ""
        scope.launch {
            try { action() }
            catch (e: ApiException) { if (e.status == 401) onExit() else error = e.message ?: "Request failed." }
            catch (_: Exception) { error = "The server returned an unexpected response." }
            finally { busy = false }
        }
    }
    val saveReport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val id = pendingReportId
        pendingReportId = ""
        if (uri != null && id.isNotBlank()) perform {
            val pdf = api.reportPdf(token, id)
            withContext(Dispatchers.IO) {
                val stream = context.contentResolver.openOutputStream(uri) ?: throw ApiException("Could not open the selected location.")
                stream.use { it.write(pdf) }
            }
            notice = "Report saved."
        }
    }
    fun loadAppointments() = perform { appointments = api.appointments(token).objects(); syncAppointments(appointments); loadedAppointments = true; pendingBookingCheck = false }
    fun openSection(target: String) {
        section = target; page = ""; error = ""; notice = ""; profileDirty = false
        if (target == "Profile" && profile == null) perform { profile = api.profile(token) }
        else if (target != "Profile" && !loadedAppointments) loadAppointments()
    }
    LaunchedEffect(Unit) { loadAppointments() }
    fun leaveProfileEdit(target: String) {
        if (page == "Edit profile" && profileDirty) discardTarget = target
        else openSection(target)
    }
    BackHandler(enabled = page.isNotEmpty()) { if (!busy) leaveProfileEdit(section) }
    if (discardTarget != null) {
        AlertDialog(onDismissRequest = { discardTarget = null }, title = { Text("Discard changes?") },
            text = { Text("Your profile changes haven't been saved.") },
            confirmButton = { TextButton(onClick = { val target = discardTarget!!; discardTarget = null; openSection(target) }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { discardTarget = null }) { Text("Keep editing") } })
    }
    if (showSignOut) {
        AlertDialog(onDismissRequest = { showSignOut = false }, title = { Text("Sign out?") },
            text = { Text("You will return to the sign-in screen.") },
            confirmButton = { TextButton(onClick = { showSignOut = false; perform { try { api.logout(token) } finally { onExit() } } }) { Text("Sign out") } },
            dismissButton = { TextButton(onClick = { showSignOut = false }) { Text("Cancel") } })
    }
    Scaffold(topBar = {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PortalLogo(40.dp)
                    Column {
                        Text("LIFE CARE", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        InternetIndicator()
                    }
                }
                if (page.isEmpty()) TextButton(enabled = !busy, onClick = { showSignOut = true }) { Text("Sign out") }
            }
        }
    }, bottomBar = {
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            listOf("Appointments", "Results", "Profile").forEach { item ->
                NavigationBarItem(selected = item == section, onClick = {
                    if (!busy) {
                        if (page == "Edit profile" && profileDirty) discardTarget = item
                        else openSection(item)
                    }
                }, icon = { Icon(painterResource(when (item) { "Appointments" -> R.drawable.nav_calendar; "Results" -> R.drawable.nav_results; else -> R.drawable.nav_profile }), contentDescription = null) }, label = { Text(item) },
                    colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer, selectedIconColor = MaterialTheme.colorScheme.primary, selectedTextColor = MaterialTheme.colorScheme.primary))
            }
        }
    }) { padding ->
        val pageScroll = key(section, page) { rememberScrollState() }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(pageScroll).padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (page.isBlank()) PatientSectionHeader(section) else Text(page, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (busy) { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()); Text("Loading…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (error.isNotEmpty()) PatientNotice(error, true)
            if (notice.isNotEmpty()) PatientNotice(notice, false)
            if (page.isNotEmpty()) TextButton(enabled = !busy, onClick = { leaveProfileEdit(section) }) { Text("‹ Back") }
            when (section) {
                "Appointments" -> if (page == "Check-in pass" && passAppointment != null) {
                    CheckInPass(passAppointment!!)
                } else if (page == "Book appointment") {
                    LiveBooking(catalog, busy) { date, reason, selected ->
                        perform {
                            try {
                                api.book(token, JSONObject().put("appointment_date", date.atZone(ZoneId.systemDefault()).toInstant().toString()).put("reason", reason).put("testIds", JSONArray(selected)))
                            } catch (e: ApiException) {
                                if (e.status == 0 || e.status >= 500) { pendingBookingCheck = true; page = "" }
                                throw e
                            }
                            page = ""; pendingBookingCheck = true
                            try { appointments = api.appointments(token).objects(); syncAppointments(appointments); loadedAppointments = true; pendingBookingCheck = false; notice = "Appointment booked." }
                            catch (e: ApiException) { if (e.status == 401) throw e else notice = "Appointment booked. Refresh to update the list." }
                        }
                    }
                } else {
                    if (loadedAppointments) PatientOverview(appointments)
                    Button(modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp), enabled = !busy && !pendingBookingCheck, onClick = { perform { catalog = api.tests(token).objects(); page = "Book appointment" } }) { Text("+   Book appointment", fontWeight = FontWeight.SemiBold) }
                    LaboratoryContactCard()
                    if (pendingBookingCheck) Text("Refresh your appointments to check the previous booking before trying again.", color = MaterialTheme.colorScheme.error)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Your appointments", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        TextButton(enabled = !busy, onClick = { loadAppointments() }) { Text("Refresh") }
                    }
                    if (!busy && loadedAppointments && appointments.isEmpty()) PatientEmpty("No appointments yet", "When you book a visit, you’ll find the details here.", R.drawable.nav_calendar)
                    appointments.forEach { appt ->
                        LiveCard {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("YOUR VISIT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                StatusPill(appt.text("status"))
                            }
                            Text(formatDate(appt.text("appointment_date")), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DetailLine("Reason", appt.text("reason"))
                            val tests = appt.optJSONArray("tests")?.objects().orEmpty().joinToString { it.text("name") }
                            if (tests.isNotBlank()) DetailLine("Tests", tests)
                            if (appt.text("net_amount").isNotBlank()) DetailLine("Payment", "LKR ${appt.text("net_amount")} · ${appt.text("payment_status")}")
                            if (appt.text("status") == "SCHEDULED") {
                                OutlinedButton(enabled = !busy, onClick = { passAppointment = appt; page = "Check-in pass" }) { Text("Show check-in pass") }
                                var confirm by remember(appt.text("id")) { mutableStateOf(false) }
                                if (confirm) {
                                    Text("Cancel this appointment?")
                                    Row { TextButton(enabled = !busy, onClick = { perform { api.cancel(token, appt.text("id")); reminders.cancel(appt.text("id")); reminderRevision++; confirm = false; try { appointments = api.appointments(token).objects(); syncAppointments(appointments); notice = "Appointment cancelled." } catch (e: ApiException) { if (e.status == 401) throw e else notice = "Appointment cancelled. Refresh to update the list." } } }) { Text("Confirm cancellation") }; TextButton(onClick = { confirm = false }) { Text("Keep") } }
                                } else TextButton(enabled = !busy, onClick = { confirm = true }) { Text("Cancel appointment") }
                                val id = appt.text("id")
                                val isEnabled = remember(id, reminderRevision) { reminders.enabled(id) }
                                TextButton(enabled = !busy, onClick = {
                                    if (isEnabled) { reminders.cancel(id); reminderRevision++; notice = "Reminder removed." }
                                    else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                        pendingReminder = id to appt.text("appointment_date")
                                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        notice = if (reminders.schedule(id, appt.text("appointment_date"))) "Reminder set for about 24 hours before your appointment." else "Reminders need an appointment more than 24 hours away."
                                        reminderRevision++
                                    }
                                }) { Text(if (isEnabled) "Remove reminder" else "Remind me a day before") }
                            }
                        }
                    }
                }
                "Results" -> if (page == "Report") {
                    if (reportAppointmentId.isNotBlank()) {
                        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                            pendingReportId = reportAppointmentId
                            saveReport.launch("LifeCare_Report.pdf")
                        }) { Text("Save PDF report") }
                        OutlinedButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                            perform {
                                val pdf = api.reportPdf(token, reportAppointmentId)
                                val file = withContext(Dispatchers.IO) {
                                    val directory = java.io.File(context.cacheDir, "shared_reports")
                                    if (!directory.exists() && !directory.mkdirs()) throw ApiException("Could not prepare the report for sharing.")
                                    java.io.File(directory, "LifeCare_Report_${java.util.UUID.randomUUID()}.pdf").apply { writeBytes(pdf) }
                                }
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    clipData = android.content.ClipData.newRawUri("Report", uri)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share report"))
                            }
                        }) { Text("Share PDF report") }
                    }
                    if (results.isEmpty() && !busy) Text("No results were returned for this appointment.")
                    results.forEach { result -> LiveCard {
                        Text(result.text("test_name"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${result.text("result_value")} ${result.text("unit")}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        if (result.text("reference_range").isNotBlank()) Text("Reference range: ${result.text("reference_range")}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        if (!result.optBoolean("is_normal", true)) Text("Outside reference range", color = MaterialTheme.colorScheme.error)
                    } }
                } else {
                    val completed = appointments.filter { it.text("status") == "COMPLETED" }
                    OutlinedButton(enabled = !busy, onClick = { loadAppointments() }) { Text("Refresh") }
                    if (completed.isEmpty() && !busy && loadedAppointments) PatientEmpty("No reports yet", "Your completed laboratory reports will appear here.", R.drawable.nav_results)
                    completed.forEach { appt -> LiveCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("LAB REPORT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant); StatusPill("COMPLETED") }
                        Text(formatDate(appt.text("appointment_date")), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(appt.text("reason"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(enabled = !busy, onClick = { perform { results = api.results(token, appt.text("id")).objects(); reportAppointmentId = appt.text("id"); page = "Report" } }) { Text("View report →") }
                    } }
                }
                "Profile" -> {
                    if (page == "Change password") LivePassword(busy) { body -> perform { api.changePassword(token, body); offline.invalidateCurrent(); page = ""; notice = "Password changed. Sign in online with your new password to restore offline access." } }
                    else if (page == "Two-factor authentication" && profile != null) TwoFactorSettings(api, token, profile!!.optJSONObject("user") ?: JSONObject(), onUpdated = { perform { profile = api.profile(token); page = ""; notice = "Security settings updated." } }, onSessionExpired = onExit)
                    else if (profile != null && page == "Edit profile") ProfileEditor(profile!!, busy, onDirty = { profileDirty = it }, onSave = { body -> perform { profile = api.updateProfile(token, body); profileDirty = false; page = ""; notice = "Profile updated." } })
                    else if (profile != null) {
                        OutlinedButton(enabled = !busy, onClick = { perform { profile = api.profile(token) } }) { Text("Refresh profile") }
                        ProfileSummary(profile!!, busy, onEdit = { page = "Edit profile" }, onPassword = { page = "Change password" }, onTwoFactor = { page = "Two-factor authentication" }, resultAlertsEnabled = resultAlertsEnabled, resultAlertStatus = resultAlertStatus, onToggleResultAlerts = { enabled ->
                        if (!enabled) { resultAlertsEnabled = false; resultBaseline = null; resultAlertStatus = "" }
                        else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) resultPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) resultAlertStatus = "Allow notifications in phone settings to receive alerts."
                        else { resultBaseline = null; resultAlertsEnabled = true; resultAlertStatus = "Checking for new reports while the app is open." }
                        })
                    }
                    else if (!busy) OutlinedButton(onClick = { perform { profile = api.profile(token) } }) { Text("Load profile") }
                }
            }
        }
    }
}

@Composable private fun LaboratoryContactCard() {
    val context = LocalContext.current
    val address = stringResource(R.string.laboratory_address).trim()
    val phone = stringResource(R.string.laboratory_phone).trim()
    val secondaryPhone = stringResource(R.string.laboratory_phone_secondary).trim()
    val phones = listOf(phone, secondaryPhone).filter { it.isNotBlank() }
    var message by remember { mutableStateOf("") }
    var choosingPhone by remember { mutableStateOf(false) }
    fun open(intent: Intent) {
        try { context.startActivity(intent); message = "" }
        catch (_: ActivityNotFoundException) { message = "No suitable app was found on this phone." }
        catch (_: SecurityException) { message = "This action could not be opened on this phone." }
    }
    if (choosingPhone) AlertDialog(
        onDismissRequest = { choosingPhone = false },
        title = { Text("Choose a phone number") },
        text = { Column { phones.forEach { number ->
            TextButton(onClick = { choosingPhone = false; open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))) }) { Text(number) }
        } } },
        confirmButton = { TextButton(onClick = { choosingPhone = false }) { Text("Cancel") } }
    )
    LiveCard {
        Text("Visit or contact the laboratory", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (address.isBlank() && phones.isEmpty()) Text("Contact details will be available once confirmed by the laboratory.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (address.isNotBlank()) Text(address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (phones.isNotEmpty()) Text(phones.joinToString(" / "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(modifier = Modifier.weight(1f), enabled = address.isNotBlank(), onClick = {
                val destination = if (address.startsWith("https://")) Uri.parse(address) else Uri.parse("geo:0,0?q=${Uri.encode(address)}")
                open(Intent(Intent.ACTION_VIEW, destination))
            }) { Text("Directions") }
            OutlinedButton(modifier = Modifier.weight(1f), enabled = phones.isNotEmpty(), onClick = {
                if (phones.size == 1) open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phones.first(), null))) else choosingPhone = true
            }) { Text("Call") }
        }
        if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable private fun PatientSectionHeader(section: String) {
    val description = when (section) {
        "Appointments" -> "Schedule visits and keep track of your laboratory care."
        "Results" -> "Find your completed laboratory reports."
        else -> "Your personal details, all in one place."
    }
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFFE8F1FF), Color(0xFFF5FAFF))), RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = 15.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("LIFE CARE · PATIENT PORTAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Text(if (section == "Appointments") "Health overview" else section, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun PatientOverview(appointments: List<JSONObject>) {
    val scheduled = appointments.count { it.text("status") == "SCHEDULED" }
    val completed = appointments.count { it.text("status") == "COMPLETED" }
    val tests = appointments.sumOf { it.optJSONArray("tests")?.length() ?: 0 }
    val pending = appointments.count { it.text("payment_status") == "PENDING" }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OverviewCard("Scheduled visits", scheduled.toString(), "Scheduled appointments", R.drawable.nav_calendar, Modifier.weight(1f))
            OverviewCard("Completed visits", completed.toString(), "Reports may be available", R.drawable.nav_results, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OverviewCard("Tests ordered", tests.toString(), "Across all bookings", R.drawable.nav_results, Modifier.weight(1f))
            OverviewCard("Pending billing", pending.toString(), "Invoices marked pending", R.drawable.nav_profile, Modifier.weight(1f))
        }
    }
}

@Composable private fun OverviewCard(label: String, value: String, caption: String, icon: Int, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().heightIn(min = 100.dp).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun PatientNotice(message: String, isError: Boolean) {
    val background = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val foreground = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
    Text(message, modifier = Modifier.fillMaxWidth().background(background, RoundedCornerShape(14.dp)).padding(14.dp), color = foreground, style = MaterialTheme.typography.bodyMedium)
}

@Composable private fun PatientEmpty(title: String, description: String, icon: Int) {
    LiveCard {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)).padding(10.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable private fun StatusPill(status: String) {
    val background = when (status) { "COMPLETED" -> Color(0xFFDCFCE7); "CANCELLED" -> Color(0xFFFEE2E2); else -> Color(0xFFDBEAFE) }
    val foreground = when (status) { "COMPLETED" -> Color(0xFF166534); "CANCELLED" -> Color(0xFF991B1B); else -> Color(0xFF1D4ED8) }
    Text(status.lowercase().replaceFirstChar { it.uppercase() }.ifBlank { "Unknown" }, modifier = Modifier.background(background, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp), color = foreground, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
}

@Composable private fun DetailLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable private fun LiveCard(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable private fun LiveBooking(catalog: List<JSONObject>, busy: Boolean, onBook: (LocalDateTime, String, List<String>) -> Unit) {
    val context = LocalContext.current
    var date by remember { mutableStateOf<LocalDate?>(null) }
    var time by remember { mutableStateOf<LocalTime?>(null) }
    var reason by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var error by remember { mutableStateOf("") }
    var confirming by remember { mutableStateOf(false) }
    if (confirming) {
        AlertDialog(onDismissRequest = { confirming = false }, title = { Text("Confirm appointment") },
            text = { Text("${date} at ${time}\nReason: ${reason.trim()}\nTests: ${catalog.filter { it.text("id") in selected }.joinToString { it.text("name") }}") },
            confirmButton = { TextButton(onClick = { confirming = false; val d = date; val t = time; if (d != null && t != null) onBook(LocalDateTime.of(d, t), reason.trim(), selected.toList()) }) { Text("Confirm booking") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Review") } })
    }
    Text("When would you like to visit?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = { val d = date ?: LocalDate.now(); DatePickerDialog(context, { _, y, m, day -> date = LocalDate.of(y, m + 1, day) }, d.year, d.monthValue - 1, d.dayOfMonth).apply { datePicker.minDate = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.show() }) { Text(date?.toString() ?: "Choose date") }
    OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = { val t = time ?: LocalTime.now(); TimePickerDialog(context, { _, h, m -> time = LocalTime.of(h, m) }, t.hour, t.minute, false).show() }) { Text(time?.toString() ?: "Choose time") }
    OutlinedTextField(reason, { reason = it }, label = { Text("Reason for visit") }, modifier = Modifier.fillMaxWidth(), enabled = !busy, shape = RoundedCornerShape(16.dp))
    Text("Select tests", fontWeight = FontWeight.Bold)
    if (selected.isNotEmpty()) Text("${selected.size} selected", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    if (catalog.isEmpty()) Text("No tests are available.")
    catalog.forEach { test ->
        val id = test.text("id")
        Row(Modifier.fillMaxWidth().toggleable(value = id in selected, enabled = !busy, role = Role.Checkbox, onValueChange = { selected = if (it) selected + id else selected - id }), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = id in selected, enabled = !busy, onCheckedChange = null)
            Text("${test.text("name")} · LKR ${test.text("price")}")
        }
    }
    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    Button(modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp), enabled = !busy, onClick = {
        val d = date; val t = time
        error = when { d == null || t == null -> "Choose a date and time."; LocalDateTime.of(d, t).isBefore(LocalDateTime.now()) -> "Choose a future date and time."; reason.isBlank() -> "Enter a reason."; selected.isEmpty() -> "Select at least one test."; else -> "" }
        if (error.isEmpty() && d != null && t != null) confirming = true
    }) { Text("Schedule appointment") }
}

@Composable private fun ProfileSummary(data: JSONObject, busy: Boolean, onEdit: () -> Unit, onPassword: () -> Unit, onTwoFactor: () -> Unit, resultAlertsEnabled: Boolean, resultAlertStatus: String, onToggleResultAlerts: (Boolean) -> Unit) {
    val user = data.optJSONObject("user") ?: JSONObject()
    val patient = data.optJSONObject("patient") ?: JSONObject()
    val name = listOf(user.text("firstName"), user.text("lastName")).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Patient" }
    LiveCard {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.nav_profile), contentDescription = null, modifier = Modifier.size(52.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp)).padding(13.dp), tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(user.text("email"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    LiveCard {
        Text("Contact details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        ProfileValue("Phone", patient.text("phone"))
        ProfileValue("Emergency contact", patient.text("emergencyContact"))
        val address = listOf(patient.text("streetAddress"), patient.text("city"), patient.text("district")).filter { it.isNotBlank() }.joinToString(", ")
        ProfileValue("Address", address)
    }
    LiveCard {
        Text("Health details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        ProfileValue("Blood group", patient.text("bloodGroup"))
        ProfileValue("Allergies", patient.text("allergies"))
        ProfileValue("Medical notes", patient.text("medicalNotes"))
    }
    LiveCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Result alerts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Checks every few minutes while this app is open. Turn on each time you sign in.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = resultAlertsEnabled, onCheckedChange = onToggleResultAlerts, enabled = !busy)
        }
        if (resultAlertStatus.isNotEmpty()) Text(resultAlertStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    LiveCard {
        Text("Two-factor authentication", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val status = if (!user.has("twoFactorEnabled") || user.isNull("twoFactorEnabled")) "Status unavailable"
            else if (user.optBoolean("twoFactorEnabled")) "Enabled" else "Not enabled"
        Text(status, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Text("Add a verification step to your account.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(enabled = !busy, onClick = onTwoFactor) { Text("Manage security") }
    }
    Button(modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp), enabled = !busy, onClick = onEdit) { Text("Edit profile") }
    OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = onPassword) { Text("Change password") }
}

@Composable private fun ProfileValue(label: String, value: String) {
    DetailLine(label, value.ifBlank { "Not provided" })
}

@Composable private fun ProfileEditor(data: JSONObject, busy: Boolean, onDirty: (Boolean) -> Unit, onSave: (JSONObject) -> Unit) {
    val user = data.optJSONObject("user") ?: JSONObject()
    val patient = data.optJSONObject("patient") ?: JSONObject()
    val fields = listOf(
        Triple("firstName", "First name", "Personal details"), Triple("lastName", "Last name", "Personal details"),
        Triple("phone", "Phone", "Contact details"), Triple("emergencyContactNumber", "Emergency contact", "Contact details"),
        Triple("streetAddress", "Street address", "Address"), Triple("city", "City", "Address"), Triple("district", "District", "Address"),
        Triple("bloodGroup", "Blood group", "Health details"), Triple("allergies", "Allergies", "Health details"), Triple("medicalNotes", "Medical notes", "Health details")
    )
    val original = remember(data) { fields.associate { (key, _, _) -> key to when (key) { "firstName", "lastName" -> user.text(key); "emergencyContactNumber" -> patient.text("emergencyContact"); else -> patient.text(key) } } }
    val values = remember(data) { mutableStateMapOf<String, String>().apply { putAll(original) } }
    var validation by remember { mutableStateOf("") }
    Text("Update your details below.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    fields.groupBy { it.third }.forEach { (group, entries) ->
        LiveCard {
            Text(group, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            entries.forEach { (key, label, _) ->
                OutlinedTextField(values[key].orEmpty(), { input -> values[key] = input; validation = ""; onDirty(values.any { it.value != original[it.key] }) },
                    label = { Text(label) }, enabled = !busy, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = if (key == "phone" || key == "emergencyContactNumber") KeyboardType.Phone else KeyboardType.Text))
            }
        }
    }
    if (validation.isNotEmpty()) PatientNotice(validation, true)
    Button(modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp), enabled = !busy, onClick = {
        val removed = original.any { (key, value) -> value.isNotBlank() && values[key].orEmpty().isBlank() }
        val invalidName = listOf("firstName", "lastName").any { key -> values[key].orEmpty().trim().let { it.isNotEmpty() && it.length < 2 } }
        validation = when {
            removed -> "Existing details cannot be cleared in the app yet. Please restore the value or contact the laboratory."
            invalidName -> "First and last names must each have at least 2 characters when provided."
            else -> ""
        }
        if (validation.isEmpty()) onSave(JSONObject().apply {
            fields.forEach { (key, _, _) ->
                val nameChanged = values["firstName"] != original["firstName"] || values["lastName"] != original["lastName"]
                if (values[key] != original[key] || (nameChanged && key in listOf("firstName", "lastName"))) put(key, values[key].orEmpty().trim())
            }
        })
    }) { Text("Save changes") }
}

@Composable private fun LivePassword(busy: Boolean, onSave: (JSONObject) -> Unit) {
    var current by remember { mutableStateOf("") }; var next by remember { mutableStateOf("") }; var confirm by remember { mutableStateOf("") }; var error by remember { mutableStateOf("") }
    @Composable fun PasswordField(label: String, value: String, change: (String) -> Unit) { OutlinedTextField(value, change, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)) }
    PasswordField("Current password", current) { current = it }; PasswordField("New password", next) { next = it }; PasswordField("Confirm new password", confirm) { confirm = it }
    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    Button(enabled = !busy, onClick = {
        error = when { current.isBlank() -> "Enter your current password."; next.length < 8 || next.none { it.isUpperCase() } || next.none { it.isLowerCase() } || next.none { it.isDigit() } -> "Use at least 8 characters with uppercase, lowercase and a number."; next != confirm -> "Passwords do not match."; else -> "" }
        if (error.isEmpty()) onSave(JSONObject().put("currentPassword", current).put("newPassword", next).put("confirmPassword", confirm))
    }) { Text("Update password") }
}
