package com.lifecare.lis

import android.app.DatePickerDialog
import android.util.Patterns
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun RegistrationScreen(api: PatientApi, onBack: () -> Unit, onRegistered: suspend (String, String, String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var birthDate by rememberSaveable { mutableStateOf("") }
    var gender by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = onBack) { Text("‹ Back to sign in") }
            Text("Create account", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Enter your details to get started with Life Care.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!api.configured) Text("Patient registration will be available after the laboratory server is connected.")
            OutlinedTextField(name, { name = it }, label = { Text("Full name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedButton(onClick = {
                val today = LocalDate.now()
                DatePickerDialog(context, { _, year, month, day -> birthDate = LocalDate.of(year, month + 1, day).toString() }, today.year, today.monthValue - 1, today.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
            }, modifier = Modifier.fillMaxWidth()) { Text(if (birthDate.isEmpty()) "Choose date of birth" else "Date of birth: $birthDate") }
            Text("Gender", style = MaterialTheme.typography.labelLarge)
            listOf(listOf("Male", "Female"), listOf("Other", "Prefer not to say")).forEach { options ->
                Row(Modifier.fillMaxWidth()) {
                    options.forEach { option ->
                        Row(Modifier.weight(1f).selectable(selected = gender == option, enabled = !loading, role = Role.RadioButton, onClick = { gender = option }), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = gender == option, onClick = null, enabled = !loading)
                            Text(option, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            OutlinedTextField(email, { email = it }, label = { Text("Email address") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            OutlinedTextField(phone, { phone = it }, label = { Text("Phone number") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            OutlinedTextField(password, { password = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = { TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "Hide" else "Show") } })
            Text("At least 8 characters, including uppercase, lowercase and a number.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(confirm, { confirm = it }, label = { Text("Confirm password") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
            Button(onClick = {
                message = when {
                    name.trim().length < 2 -> "Enter your full name (at least 2 characters)."
                    birthDate.isEmpty() -> "Choose your date of birth."
                    gender.isEmpty() -> "Select a gender."
                    !Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() -> "Enter a valid email address."
                    phone.isBlank() -> "Enter your phone number."
                    password.length < 8 || password.none { it.isUpperCase() } || password.none { it.isLowerCase() } || password.none { it.isDigit() } -> "Check the password requirements."
                    password != confirm -> "Passwords do not match."
                    !api.configured -> "Account creation is unavailable until the server is connected. No information was submitted."
                    else -> ""
                }
                if (message.isEmpty()) {
                    loading = true
                    scope.launch {
                        try {
                            val body = JSONObject().put("name", name.trim()).put("dateOfBirth", birthDate).put("gender", gender).put("email", email.trim()).put("phone", phone.trim()).put("password", password)
                            val response = api.register(body)
                            if (response.getJSONObject("user").optString("role") != "PATIENT") throw ApiException("Unable to create a patient account.")
                            val token = response.getString("token")
                            onRegistered(token, response.getJSONObject("user").getString("id"), email.trim(), password)
                            password = ""; confirm = ""
                        } catch (e: Exception) { message = e.message ?: "Unable to register." }
                        finally { loading = false }
                    }
                }
            }, enabled = !loading, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(if (loading) "Creating account…" else "Create account") }
        }
    }
}
