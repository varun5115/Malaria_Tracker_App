package com.varun.malariatracker

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * Unified login. Everyone enters their phone number. The app looks the phone up in
 * both index files and decides:
 *   - no match          -> brand-new worker, start signup
 *   - exactly one match -> go straight in (workers never see a chooser)
 *   - more than one      -> show a "Sign in as..." chooser (dual-role / multi-role only)
 *
 * The "Healthcare Professional Login / Registration" button is a one-time registration;
 * afterwards professionals log in here with their phone like everyone else.
 */
@Composable
fun LoginScreen(
    onNewWorker: (phone: String) -> Unit,
    onReturningWorker: (phone: String, worker: CsvHelper.WorkerRecord) -> Unit,
    onProfessionalLogin: (role: String, phone: String) -> Unit,
    onRegisterProfessional: () -> Unit,
    onLanguage: () -> Unit
) {
    val context = LocalContext.current
    var phone by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    // Identities registered on this phone; non-empty once the phone is recognised,
    // which is when the password field appears.
    var identities by rememberSaveable { mutableStateOf(listOf<String>()) }
    // Non-empty only when there is more than one identity to choose between.
    var chooser by rememberSaveable { mutableStateOf(listOf<String>()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { LanguageButton(onLanguage) }

        // Welcome header (UI deck, slide 1).
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = "🦟🩺", style = MaterialTheme.typography.displaySmall)
                Text(text = t("Welcome to M3 App"), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(text = t("Malaria surveillance for workers"), color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(text = t("Enter your mobile number to begin."), color = MaterialTheme.colorScheme.secondary)

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it; identities = emptyList(); password = ""; chooser = emptyList() },
            label = { Text("📱  " + t("Mobile number")) },
            prefix = { Text("+91 ") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )

        if (identities.isNotEmpty()) {
            PasswordField(value = password, onValueChange = { password = it; chooser = emptyList() }, label = "Password / PIN")
        }

        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (!isValidPhone(phone)) {
                    Toast.makeText(context, t("Enter a valid 10-digit phone number"), Toast.LENGTH_SHORT).show()
                    return@Button
                }
                val p = cleanPhone(phone)
                val worker = CsvHelper.findWorkerByPhone(context, p)
                if (identities.isEmpty()) {
                    val found = buildList {
                        if (worker != null) add("Worker")
                        addAll(CsvHelper.findProfessionalRoles(context, p))
                    }
                    // Unknown number: start signup. Known number: ask for the password.
                    if (found.isEmpty()) onNewWorker(p) else identities = found
                    return@Button
                }
                // The password decides which of this phone's identities the user signs in as.
                val matches = identities.filter { CsvHelper.checkPassword(context, p, it, password) }
                when {
                    matches.isEmpty() -> Toast.makeText(context, t("Incorrect password"), Toast.LENGTH_SHORT).show()
                    matches.size == 1 -> routeTo(matches.first(), worker, p, onReturningWorker, onProfessionalLogin)
                    else -> chooser = matches // ambiguous -> let them pick
                }
            }
        ) {
            Text(t(if (identities.isEmpty()) "Login / Start" else "Login"))
        }

        // Chooser shown only when a phone maps to more than one identity.
        if (chooser.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = t("Sign in as:"), style = MaterialTheme.typography.titleMedium)
            chooser.forEach { role ->
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val p = cleanPhone(phone)
                        routeTo(role, CsvHelper.findWorkerByPhone(context, p), p, onReturningWorker, onProfessionalLogin)
                    }
                ) { Text(t(if (role == "Worker") "Worker (patient)" else role)) }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = onRegisterProfessional
        ) {
            Text("🏥  " + t("Healthcare Professional Login / Registration"))
        }
    }
}

private fun routeTo(
    role: String,
    worker: CsvHelper.WorkerRecord?,
    phone: String,
    onReturningWorker: (String, CsvHelper.WorkerRecord) -> Unit,
    onProfessionalLogin: (String, String) -> Unit
) {
    if (role == "Worker") {
        if (worker != null) onReturningWorker(phone, worker)
    } else {
        onProfessionalLogin(role, phone)
    }
}
