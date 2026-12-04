package com.lifecare.lis

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun TwoFactorSignIn(api: PatientApi, userId: String, method: String, onBack: () -> Unit, onLogin: suspend (String, String, String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = !busy) { onBack() }
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PortalLogo(72.dp)
            Text("Verify your sign-in", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(if (method == "EMAIL") "Enter the code sent to your email." else "Enter the code from your authenticator app.")
            CodeField(code, { code = it }, busy)
            if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
            Button(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                if (!validCode(code)) message = "Enter the 6-digit verification code."
                else {
                    busy = true; message = ""
                    scope.launch {
                        try {
                            val response = api.verifyTwoFactor(userId, code)
                            val role = response.getJSONObject("user").optString("role")
                            if (role !in listOf("PATIENT", "RECEPTIONIST", "TECHNICIAN", "ADMIN")) throw ApiException("This account role is not supported.")
                            code = ""; onLogin(response.getString("token"), role, response.getJSONObject("user").getString("id"))
                        } catch (e: Exception) { message = if (e is ApiException && e.status == 401) "Invalid or expired code. Try again." else e.message ?: "Verification failed." }
                        finally { busy = false }
                    }
                }
            }) { Text(if (busy) "Verifying…" else "Verify and sign in") }
            if (method == "EMAIL") TextButton(enabled = !busy, onClick = {
                busy = true; message = ""
                scope.launch { try { api.resendTwoFactor(userId); message = "A new code was requested. Check your email." } catch (e: Exception) { message = e.message ?: "Could not resend the code." } finally { busy = false } }
            }) { Text("Resend code") }
            TextButton(enabled = !busy, onClick = onBack) { Text("Back to sign in") }
        }
    }
}

@Composable
fun TwoFactorSettings(api: PatientApi, token: String, user: JSONObject, onUpdated: () -> Unit, onSessionExpired: () -> Unit) {
    val enabled = user.optBoolean("twoFactorEnabled", false)
    val known = user.has("twoFactorEnabled") && !user.isNull("twoFactorEnabled")
    var method by remember { mutableStateOf("TOTP") }
    var stage by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var qrData by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun act(action: suspend () -> Unit) {
        if (busy) return
        busy = true; message = ""
        scope.launch {
            try { action() }
            catch (e: ApiException) { if (e.status == 401) onSessionExpired() else message = e.message ?: "Request failed." }
            catch (_: Exception) { message = "Could not complete the request. Check your connection." }
            finally { busy = false }
        }
    }
    if (!known) {
        Text("Security status is unavailable. Please refresh your profile before changing this setting.")
    } else if (enabled) {
        Text("Two-factor authentication is enabled.", fontWeight = FontWeight.SemiBold)
        val currentMethod = user.optString("twoFactorMethod", "TOTP")
        Text(if (currentMethod == "EMAIL") "Verification method: email code" else "Verification method: authenticator app")
        if (stage != "disable") {
            OutlinedButton(enabled = !busy, onClick = { stage = "disable" }) { Text("Turn off two-factor authentication") }
        } else {
            Text(if (currentMethod == "EMAIL") "Request a code and enter it below." else "Enter the current code from your authenticator app.")
            if (currentMethod == "EMAIL") OutlinedButton(enabled = !busy, onClick = { act { api.requestDisableTwoFactor(token); message = "Code sent. Check your email." } }) { Text("Send email code") }
            CodeField(code, { code = it }, busy)
            Button(enabled = !busy, onClick = { if (!validCode(code)) message = "Enter a 6-digit code." else act { api.disableTwoFactor(token, code); code = ""; onUpdated() } }) { Text("Confirm turn off") }
            TextButton(enabled = !busy, onClick = { stage = ""; code = ""; message = "" }) { Text("Cancel") }
        }
    } else if (stage.isEmpty()) {
        Text("Choose a verification method.")
        listOf("TOTP" to "Authenticator app", "EMAIL" to "Email code").forEach { (value, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = method == value, onClick = { method = value }, enabled = !busy); Text(label) }
        }
        Button(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
            act { val response = api.setupTwoFactor(token, method); secret = response.getString("secret"); qrData = response.optString("qrCodeDataUrl"); stage = "confirm" }
        }) { Text(if (busy) "Setting up…" else "Set up two-factor authentication") }
    } else {
        Text(if (method == "EMAIL") "Enter the code sent to your email." else "Add this account to your authenticator app, then enter its 6-digit code.")
        if (method == "TOTP") {
            val qr = remember(qrData) { try { val bytes = Base64.decode(qrData.substringAfter(',', ""), Base64.DEFAULT); BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() } catch (_: Exception) { null } }
            if (qr != null) Image(qr, contentDescription = "Authenticator setup QR code", modifier = Modifier.size(180.dp))
            Text("Or enter this setup key manually:", style = MaterialTheme.typography.bodySmall)
            androidx.compose.foundation.text.selection.SelectionContainer { Text(secret, fontWeight = FontWeight.Bold) }
            Text("Keep this key private.", style = MaterialTheme.typography.bodySmall)
        }
        CodeField(code, { code = it }, busy)
        Button(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
            if (!validCode(code)) message = "Enter a 6-digit code." else act { api.confirmTwoFactor(token, method, secret, code); secret = ""; qrData = ""; code = ""; onUpdated() }
        }) { Text(if (busy) "Confirming…" else "Confirm and enable") }
        TextButton(enabled = !busy, onClick = { stage = ""; secret = ""; qrData = ""; code = ""; message = "" }) { Text("Cancel setup") }
    }
    if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable private fun CodeField(code: String, onChange: (String) -> Unit, busy: Boolean) {
    OutlinedTextField(value = code, onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) onChange(it) }, label = { Text("6-digit code") }, singleLine = true, enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
}
private fun validCode(code: String) = code.length == 6 && code.all { it in '0'..'9' }
