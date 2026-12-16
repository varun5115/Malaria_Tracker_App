package com.varun.malariatracker

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.format.DateTimeFormatter

/**
 * Proforma header + Section I, over three pages:
 *   0. Header: Patient ID (assigned at registration), date and device location (automatic),
 *      PHC/UHC, construction site name, address
 *   1. Q1–Q6, ending in "Save & Register" (the worker is REGISTERED from here on)
 *   2. Q7–Q8
 * Once registered, pages 0 and 1 are read-only. Answers live in the worker's draft.
 * Right after Save & Register a "Registration Complete" view shows the Patient ID.
 * The proforma's NIMR ID is for NIMR staff, so that column is left blank.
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
    // A returning registered worker resumes after the frozen pages.
    LaunchedEffect(Unit) { if (registered && page < 2) page = 2 }

    // Header
    var registrationDate by rememberDraft(draftKey, "demo.date", LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")))
    var phcUhc by rememberDraft(draftKey, "demo.phcUhc")
    var constructionSite by rememberDraft(draftKey, "demo.site")
    var address by rememberDraft(draftKey, "demo.address")
    var geo by rememberDraft(draftKey, "demo.geo")
    var geoAt by rememberDraft(draftKey, "demo.geoAt")

    // Q1–Q6
    var name by rememberDraft(draftKey, "demo.name")
    var dob by rememberDraft(draftKey, "demo.dob")
    var gender by rememberDraft(draftKey, "demo.gender", "Male")
    var alternateMobile by rememberDraft(draftKey, "demo.altMobile")
    var govIdType by rememberDraft(draftKey, "demo.govIdType", "Aadhaar")
    var otherIdType by rememberDraft(draftKey, "demo.otherIdType")
    var govIdNumber by rememberDraft(draftKey, "demo.govIdNumber")
    var confirmed by rememberDraft(draftKey, "demo.confirmed")

    // Q7–Q8
    var presentAddress by rememberDraft(draftKey, "demo.presentAddress")
    var permanentAddress by rememberDraft(draftKey, "demo.permanentAddress")

    // The password is only kept on screen (not in the draft) and is saved at Save & Register.
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }

    var confirmCancel by remember { mutableStateOf(false) }

    val age = ageFrom(dob)?.toString() ?: ""

    fun buildRow(id: String): String {
        val idType = if (govIdType == "Other") withOther(govIdType, otherIdType) else govIdType
        return listOf(
            id, "", constructionSite, phcUhc, address, geo, geoAt, registrationDate,
            name, formatDate(dob), age, gender, if (byContractor) "" else phone, cleanPhone(alternateMobile),
            idType, govIdNumber, presentAddress, permanentAddress, Lang.current
        ).joinToString(",") { CsvHelper.escapeCsv(it) }
    }

    // Registration Complete: confirms the new Patient ID before going on.
    if (registered && confirmed.isBlank()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "✅", style = MaterialTheme.typography.displayMedium)
            Text(text = t("Registration Complete"), style = MaterialTheme.typography.headlineMedium)
            Text(text = t("Patient ID") + ": $patientId", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            if (geo.isNotBlank()) Text(text = t("Location captured") + ": $geo", color = MaterialTheme.colorScheme.secondary)
            Text(text = t("Next, please answer a few questions about your health and travel."))
            Button(modifier = Modifier.fillMaxWidth(), onClick = { confirmed = "yes"; page = 2 }) { Text(t("Continue")) }
        }
        return
    }

    FormPager(
        pageCount = 3,
        page = page,
        onPageChange = { page = it },
        finishLabel = "Continue to Medical History",
        nextLabel = { p -> if (p == 1 && !registered) "Save & Register" else "Next" },
        validatePage = { p ->
            when {
                registered && p < 2 -> null
                p == 0 -> missing(
                    "PHC/UHC" to phcUhc,
                    "Name of the construction site" to constructionSite,
                    "Address" to address,
                    "Geographical location" to geo
                )
                p == 1 -> missing(
                    "1. Full name (as per ID)" to name,
                    "2. Date of Birth" to fullDate(dob),
                    "3. Gender" to gender,
                    "6. Government ID type" to govIdType,
                    "Specify ID type" to (if (govIdType == "Other") otherIdType else "-"),
                    "ID Number" to govIdNumber
                ) ?: when {
                    ageFrom(dob) == null -> t("Date of birth can't be in the future")
                    !byContractor && !isValidPhone(phone) -> t("Enter a valid 10-digit Mobile Number")
                    alternateMobile.isNotBlank() && !isValidPhone(alternateMobile) -> t("Alternate number must be 10 digits")
                    govIdType == "Aadhaar" && !isValidAadhaar(govIdNumber) -> t("Aadhaar number must be 12 digits")
                    byContractor -> null
                    else -> passwordError(password, confirmPassword)
                }
                else -> missing(
                    "7. Present Address" to presentAddress,
                    "8. Permanent Address (Home Town)" to permanentAddress
                )
            }
        },
        onPageComplete = { p ->
            if (p == 1 && !registered) {
                // REGISTERED: write the worker and the first part of their proforma now.
                val id = if (byContractor) CsvHelper.nextLabourerId(context, contractorId, name) else CsvHelper.nextPatientId(context)
                CsvHelper.upsertWorker(context, id, if (byContractor) "" else phone, CsvHelper.STATUS_REGISTERED, contractorId, name)
                if (!byContractor) CsvHelper.setPassword(context, phone, "Worker", password)
                CsvHelper.upsertRow(context, "Demographics", CsvHelper.DEMOGRAPHICS_HEADER, id, buildRow(id))
                Toast.makeText(context, t("Registered! Patient ID") + ": $id", Toast.LENGTH_LONG).show()
                onRegistered(id, name)
            }
        },
        onFinish = {
            Drafts.put(context, draftKey, "row:Demographics", buildRow(patientId))
            onNavigateNext(name)
        },
        header = {
            Text(text = "📝  " + t("Registration"), style = MaterialTheme.typography.headlineMedium)
            if (registered) Text(text = t("Patient ID") + ": $patientId", color = MaterialTheme.colorScheme.secondary)
        },
        footer = {
            if (!registered) {
                TextButton(modifier = Modifier.fillMaxWidth(), onClick = { confirmCancel = true }) {
                    Text(t("Cancel registration"))
                }
            }
        }
    ) { p ->
        val editable = !registered
        if (registered && p < 2) {
            Text(text = t("These details are saved and can no longer be changed."), color = MaterialTheme.colorScheme.secondary)
        }
        when (p) {
            0 -> {
                Text(text = t("General details"), style = MaterialTheme.typography.titleMedium)
                ReadOnlyLine(t("Patient ID"), if (registered) patientId else t("Assigned on registration"))
                ReadOnlyLine(t("Date"), registrationDate)
                LabeledDropdown(label = "PHC/UHC", options = PHC_UHC, selected = phcUhc, onSelect = { phcUhc = it }, enabled = editable)
                FormField(value = constructionSite, onValueChange = { constructionSite = it }, label = "Name of the construction site", enabled = editable)
                FormField(value = address, onValueChange = { address = it }, label = "Address", enabled = editable)
                Text(text = fieldLabel("Geographical location", true), style = MaterialTheme.typography.bodyLarge)
                if (editable) {
                    LocationCapture(value = geo, onCaptured = {
                        geo = it
                        geoAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
                    })
                } else {
                    Text(text = "$geo  ($geoAt)", color = MaterialTheme.colorScheme.secondary)
                }
            }
            1 -> {
                FormField(value = name, onValueChange = { name = it }, label = "1. Full name (as per ID)", enabled = editable)
                DateField(value = dob, onValueChange = { dob = it }, label = "2. Date of Birth", enabled = editable)
                ReadOnlyLine(t("Age (in completed years)"), age.ifBlank { "—" })
                RadioGroup(title = "3. Gender", options = listOf("Male", "Female", "Other"), selected = gender, onSelect = { gender = it }, enabled = editable)
                if (!byContractor) {
                    // The number used to register cannot be changed; an alternate number goes below.
                    FormField(value = phone, onValueChange = {}, label = "4. Mobile number", enabled = false)
                }
                FormField(value = alternateMobile, onValueChange = { alternateMobile = it }, label = "5. Alternate contact number", keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone, enabled = editable, required = false)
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
            }
        }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text(t("Cancel registration?")) },
            text = { Text(t("Everything entered so far will be deleted.")) },
            confirmButton = { TextButton(onClick = { confirmCancel = false; onCancel() }) { Text(t("Cancel registration")) } },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text(t("Keep going")) } }
        )
    }
}

/** PHC/UHC options for the proforma header, as given by NIMR. */
private val PHC_UHC = listOf("Cortalim", "Madgaon", "Panjim", "Candolim")

/** Completed years from a DDMMYYYY date of birth; null if incomplete or in the future. */
fun ageFrom(dobDigits: String): Int? {
    if (dobDigits.length != 8) return null
    val dob = runCatching {
        LocalDate.of(dobDigits.substring(4).toInt(), dobDigits.substring(2, 4).toInt(), dobDigits.substring(0, 2).toInt())
    }.getOrNull() ?: return null
    if (dob.isAfter(LocalDate.now())) return null
    return Period.between(dob, LocalDate.now()).years
}

/** A label and a value the user cannot edit (filled in by the app). */
@Composable
fun ReadOnlyLine(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}
