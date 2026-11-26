package com.varun.malariatracker

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * Section I – personal details, over two pages:
 *   0. Q1–Q6, ending in "Save & Register" (the worker is REGISTERED from here on)
 *   1. Q7–Q9
 * Once registered, page 0 is read-only. Answers live in the worker's draft.
 * Right after Save & Register a "Registration Complete" view asks for the device
 * location (compulsory), saved in the GeoLocation column. The other proforma header
 * fields (NIMR ID, site, PHC/UHC) are for official use and are left blank.
 *
 * With a [contractorId], a contractor is registering a labourer who has no phone:
 * Q4 and the password are skipped and the ID is built from the contractor's ID.
 */
@Composable
fun DemographicsScreen(
    draftKey: String,
    phone: String,
    patientId: String, // blank until registered
    contractorId: String = "",
    onRegistered: (patientId: String, name: String) -> Unit,
    onNavigateNext: (name: String) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val registered = patientId.isNotBlank()
    val byContractor = contractorId.isNotBlank()
    var page by rememberDraftPage(draftKey, "demo.page")
    // A returning registered worker resumes after the frozen questions.
    LaunchedEffect(Unit) { if (registered && page < 1) page = 1 }

    // Q1–Q6
    var name by rememberDraft(draftKey, "demo.name")
    var dob by rememberDraft(draftKey, "demo.dob")
    var age by rememberDraft(draftKey, "demo.age")
    var gender by rememberDraft(draftKey, "demo.gender", "Male")
    var mobile by rememberDraft(draftKey, "demo.mobile", phone)
    var alternateMobile by rememberDraft(draftKey, "demo.altMobile")
    var govIdType by rememberDraft(draftKey, "demo.govIdType", "Aadhaar")
    var otherIdType by rememberDraft(draftKey, "demo.otherIdType")
    var govIdNumber by rememberDraft(draftKey, "demo.govIdNumber")
    var geo by rememberDraft(draftKey, "demo.geo")

    // Q7–Q9
    var presentAddress by rememberDraft(draftKey, "demo.presentAddress")
    var permanentAddress by rememberDraft(draftKey, "demo.permanentAddress")
    val languageOptions = listOf("Hindi", "English", "Bengali", "Other")
    var selectedLanguages by rememberDraftSet(draftKey, "demo.languages")
    var otherLanguageText by rememberDraft(draftKey, "demo.otherLanguage")

    // The password is only kept on screen (not in the draft) and is saved at Save & Register.
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }

    var confirmCancel by remember { mutableStateOf(false) }

    fun buildRow(id: String): String {
        val selectedLangs = joinInOrder(languageOptions, selectedLanguages)
        val finalLanguage =
            if ("Other" in selectedLanguages && otherLanguageText.isNotBlank()) "$selectedLangs ($otherLanguageText)"
            else selectedLangs
        val idType = if (govIdType == "Other") withOther(govIdType, otherIdType) else govIdType
        return listOf(
            id, "", "", "", "", geo, // proforma header: official use, except the device location
            name, formatDate(dob), age, gender, if (byContractor) "" else cleanPhone(mobile), cleanPhone(alternateMobile),
            idType, govIdNumber, presentAddress, permanentAddress, finalLanguage
        ).joinToString(",") { CsvHelper.escapeCsv(it) }
    }

    // Registration Complete: the device location must be captured before going on.
    if (registered && geo.isBlank()) {
        var captured by rememberSaveable { mutableStateOf("") }
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "Registration Complete", style = MaterialTheme.typography.headlineMedium)
            Text(text = "Patient ID: $patientId", color = MaterialTheme.colorScheme.secondary)
            Text(text = "Allow location access to record the worker's registration location.")
            LocationCapture(value = captured, onCaptured = { captured = it })
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = captured.isNotBlank(),
                onClick = {
                    geo = captured
                    CsvHelper.upsertRow(context, "Demographics", CsvHelper.DEMOGRAPHICS_HEADER, patientId, buildRow(patientId))
                    page = 1
                }
            ) { Text("Submit") }
        }
        return
    }

    FormPager(
        pageCount = 2,
        page = page,
        onPageChange = { page = it },
        finishLabel = "Continue to Medical History",
        nextLabel = { p -> if (p == 0 && !registered) "Save & Register" else "Next" },
        validatePage = { p ->
            if (p != 0 || registered) null
            else when {
                name.isBlank() -> "Please enter Name"
                !byContractor && !isValidPhone(mobile) -> "Enter a valid 10-digit Mobile Number"
                alternateMobile.isNotBlank() && !isValidPhone(alternateMobile) -> "Alternate number must be 10 digits"
                govIdType == "Aadhaar" && govIdNumber.isNotBlank() && !isValidAadhaar(govIdNumber) -> "Aadhaar number must be 12 digits"
                byContractor -> null
                else -> passwordError(password, confirmPassword)
            }
        },
        onPageComplete = { p ->
            if (p == 0 && !registered) {
                // REGISTERED: write the worker and the first part of their proforma now.
                val id = if (byContractor) CsvHelper.nextLabourerId(context, contractorId, name) else CsvHelper.nextPatientId(context)
                CsvHelper.upsertWorker(context, id, if (byContractor) "" else phone, CsvHelper.STATUS_REGISTERED, contractorId, name)
                if (!byContractor) CsvHelper.setPassword(context, phone, "Worker", password)
                CsvHelper.upsertRow(context, "Demographics", CsvHelper.DEMOGRAPHICS_HEADER, id, buildRow(id))
                Toast.makeText(context, "Registered! Patient ID: $id", Toast.LENGTH_LONG).show()
                onRegistered(id, name)
            }
        },
        onFinish = {
            Drafts.put(context, draftKey, "row:Demographics", buildRow(patientId))
            onNavigateNext(name)
        },
        header = {
            Text(text = "User Demographics", style = MaterialTheme.typography.headlineMedium)
            if (registered) Text(text = "Patient ID: $patientId", color = MaterialTheme.colorScheme.secondary)
        },
        footer = {
            if (!registered) {
                TextButton(modifier = Modifier.fillMaxWidth(), onClick = { confirmCancel = true }) {
                    Text("Cancel registration")
                }
            }
        }
    ) { p ->
        val editable = !registered
        if (registered && p < 1) {
            Text(text = "These details are saved and can no longer be changed.", color = MaterialTheme.colorScheme.secondary)
        }
        when (p) {
            0 -> {
                FormField(value = name, onValueChange = { name = it }, label = "1. Full name (as per ID)", enabled = editable)
                DateField(value = dob, onValueChange = { dob = it }, label = "2. Date of Birth", enabled = editable)
                FormField(value = age, onValueChange = { age = it }, label = "Age (in completed years)", keyboardType = KeyboardType.Number, enabled = editable)
                RadioGroup(title = "3. Gender", options = listOf("Male", "Female", "Other"), selected = gender, onSelect = { gender = it }, enabled = editable)
                if (!byContractor) {
                    FormField(value = mobile, onValueChange = { mobile = it }, label = "4. Mobile number", keyboardType = KeyboardType.Phone, enabled = editable)
                }
                FormField(value = alternateMobile, onValueChange = { alternateMobile = it }, label = "5. Alternate contact number (optional)", keyboardType = KeyboardType.Phone, enabled = editable)
                LabeledDropdown(label = "6. Government ID type", options = listOf("Aadhaar", "Voter ID", "Other"), selected = govIdType, onSelect = { govIdType = it }, enabled = editable)
                if (govIdType == "Other") {
                    FormField(value = otherIdType, onValueChange = { otherIdType = it }, label = "Specify ID type", enabled = editable)
                }
                FormField(value = govIdNumber, onValueChange = { govIdNumber = it }, label = "ID Number", enabled = editable)
                if (!registered && !byContractor) {
                    PasswordField(value = password, onValueChange = { password = it }, label = "Create password")
                    PasswordField(value = confirmPassword, onValueChange = { confirmPassword = it }, label = "Confirm password")
                }
            }
            else -> {
                FormField(value = presentAddress, onValueChange = { presentAddress = it }, label = "7. Present Address")
                FormField(value = permanentAddress, onValueChange = { permanentAddress = it }, label = "8. Permanent Address (Home Town)")
                CheckboxGroup(
                    title = "9. Preferred language for the app",
                    options = languageOptions,
                    selected = selectedLanguages,
                    onToggle = { opt, on -> selectedLanguages = selectedLanguages.toggle(opt, on) }
                )
                if ("Other" in selectedLanguages) {
                    FormField(value = otherLanguageText, onValueChange = { otherLanguageText = it }, label = "Please specify other language")
                }
            }
        }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Cancel registration?") },
            text = { Text("Everything entered so far will be deleted.") },
            confirmButton = { TextButton(onClick = { confirmCancel = false; onCancel() }) { Text("Cancel registration") } },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Keep going") } }
        )
    }
}
