package com.lifecare.lis

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.lifecare.lis.ui.theme.LifeCareLISTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { LifeCareLISTheme { PatientApp() } }
    }
}

@Composable
private fun PatientApp() {
    var showingIntro by rememberSaveable { mutableStateOf(true) }
    var showingRegistration by rememberSaveable { mutableStateOf(false) }
    var sessionToken by remember { mutableStateOf<String?>(null) }
    var sessionRole by remember { mutableStateOf("PATIENT") }
    val api = remember { PatientApi() }
    val context = LocalContext.current
    val offline = remember { OfflineAppointments(context) }
    val reminders = remember { AppointmentReminders(context) }
    BackHandler(enabled = showingRegistration) { showingRegistration = false }
    Crossfade(targetState = showingIntro, animationSpec = tween(450), label = "opening transition") { intro ->
    if (intro) {
        OpeningIntro(onFinished = { showingIntro = false })
    } else if (sessionToken != null) {
        if (sessionRole == "PATIENT") LivePatientScreen(api, sessionToken!!, offline, onExit = { offline.endSession(); reminders.clear(); sessionToken = null })
        else StaffScreen(api, sessionToken, sessionRole, onExit = { sessionToken = null })
    } else if (showingRegistration) {
        RegistrationScreen(api = api, onBack = { showingRegistration = false }, onRegistered = { token, id, email, password -> try { offline.prepare(email, password, id) { reminders.clear() } } catch (_: Exception) { offline.endSession(); reminders.clear() }; sessionRole = "PATIENT"; sessionToken = token; showingRegistration = false })
    } else {
        SignInScreen(api = api, offline = offline, onLogin = { token, role, id, email, password -> if (role == "PATIENT") { try { offline.prepare(email, password, id) { reminders.clear() } } catch (_: Exception) { offline.endSession(); reminders.clear() } } else { offline.endSession(); reminders.clear() }; sessionRole = role; sessionToken = token }, onRegister = { showingRegistration = true })
    }
    }
}

@Composable
private fun SignInScreen(api: PatientApi, offline: OfflineAppointments, onLogin: suspend (String, String, String, String, String) -> Unit, onRegister: () -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var signInMessage by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var twoFactorUser by remember { mutableStateOf<String?>(null) }
    var twoFactorMethod by remember { mutableStateOf("TOTP") }
    var offlineSnapshot by remember { mutableStateOf<org.json.JSONObject?>(null) }
    val scope = rememberCoroutineScope()
    if (offlineSnapshot != null) {
        OfflineAppointmentScreen(offlineSnapshot, email.trim(), onBack = { offlineSnapshot = null })
        return
    }
    if (twoFactorUser != null) {
        TwoFactorSignIn(api = api, userId = twoFactorUser!!, method = twoFactorMethod, onBack = { twoFactorUser = null; password = "" }, onLogin = { token, role, id -> onLogin(token, role, id, email.trim(), password); password = "" })
        return
    }
    Scaffold { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding)
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
        Card(
            modifier = Modifier.fillMaxWidth().widthIn(max = 448.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
            
        ) {
            PortalLogo(76.dp)
            Spacer(Modifier.height(12.dp))
            Text("LIFE CARE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("Welcome back", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Text("Sign in to your laboratory account", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            InternetIndicator()
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email address") },
                modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") },
                modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { passwordVisible = !passwordVisible }) {
                        Text(if (passwordVisible) "Hide" else "Show")
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            Spacer(Modifier.height(24.dp))
            Button(onClick = {
                signInMessage = when {
                    !android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() -> "Enter a valid email address."
                    password.isBlank() -> "Enter your password."
                    !api.configured -> "Sign-in is not available until the laboratory server is connected."
                    else -> ""
                }
                if (signInMessage.isEmpty()) {
                    loading = true
                    scope.launch {
                        try {
                            val result = api.login(email.trim(), password)
                            if (result.optBoolean("require2FA", false)) {
                                twoFactorUser = result.getString("userId")
                                twoFactorMethod = result.optString("method", "TOTP")
                            } else {
                                val role = result.getJSONObject("user").optString("role")
                                if (role !in listOf("PATIENT", "RECEPTIONIST", "TECHNICIAN", "ADMIN")) throw ApiException("This account role is not supported.")
                                val token = result.getString("token")
                                onLogin(token, role, result.getJSONObject("user").getString("id"), email.trim(), password)
                                password = ""
                            }
                        } catch (e: NetworkUnavailableException) {
                            val saved = offline.unlock(email.trim(), password)
                            if (saved != null) { offlineSnapshot = saved; password = "" }
                            else signInMessage = "Unable to connect. No saved appointments match this email and password. Sign in online first."
                        } catch (e: Exception) { signInMessage = e.message ?: "Unable to sign in." }
                        finally { loading = false }
                    }
                }
            }, enabled = !loading, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) { Text(if (loading) "Signing in…" else "Sign in") }
            Spacer(Modifier.height(12.dp))
            if (signInMessage.isNotEmpty()) {
                Text(signInMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
            }
            if (!api.configured) Text("Sign-in will be available once the app is connected to the laboratory server.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onRegister) { Text("Create a patient account") }
        }
        }
        }
    }
}
