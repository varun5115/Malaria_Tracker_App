package com.varun.malariatracker

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Contractor home: the contractor questionnaire, registering a labourer who has no phone,
 * and the contractor's labourers (tap one to continue their proforma or open their dashboard).
 */
@Composable
fun ContractorHomeScreen(
    contractorId: String,
    contractorName: String,
    onQuestionnaire: () -> Unit,
    onRegisterLabourer: () -> Unit,
    onOpenLabourer: (CsvHelper.WorkerRecord) -> Unit
) {
    val context = LocalContext.current
    val labourers = remember { CsvHelper.labourersOf(context, contractorId) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = "👷  " + t("Contractor"), style = MaterialTheme.typography.headlineMedium)
        Text(text = "$contractorName  ·  " + t("ID") + ": $contractorId", color = MaterialTheme.colorScheme.secondary)
        Button(onClick = onQuestionnaire, modifier = Modifier.fillMaxWidth()) { Text(t("Contractor Questionnaire")) }
        Button(onClick = onRegisterLabourer, modifier = Modifier.fillMaxWidth()) { Text(t("Register a Labourer")) }
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = t("My labourers"), style = MaterialTheme.typography.titleMedium)
        if (labourers.isEmpty()) Text(text = t("No labourers registered yet."), color = MaterialTheme.colorScheme.secondary)
        labourers.forEach { w ->
            OutlinedCard(onClick = { onOpenLabourer(w) }, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(text = w.name, style = MaterialTheme.typography.titleMedium)
                    Text(text = w.patientId, color = MaterialTheme.colorScheme.secondary)
                    Text(text = t(if (w.status == CsvHelper.STATUS_COMPLETE) "Proforma complete" else "Proforma in progress"))
                }
            }
        }
    }
}

/** Contractor questionnaire — saves one row to Contractor.csv. */
@Composable
fun ContractorScreen(draftKey: String, initialName: String = "", onFinish: () -> Unit) {
    var formKey by rememberSaveable { mutableStateOf(0) }
    key(formKey) {
        val context = LocalContext.current
        var page by rememberDraftPage(draftKey)

        // General & administrative
        var contractorName by rememberDraft(draftKey, "contractorName", initialName)
        var constructionSite by rememberDraft(draftKey, "constructionSite")
        var district by rememberDraft(draftKey, "district")
        var area by rememberDraft(draftKey, "area")
        var patientName by rememberDraft(draftKey, "patientName")
        var patientMobile by rememberDraft(draftKey, "patientMobile")

        // Status
        var diagnosisStatus by rememberDraft(draftKey, "diagnosisStatus")
        var otherDiagnosis by rememberDraft(draftKey, "otherDiagnosis")
        var treatmentStatus by rememberDraft(draftKey, "treatmentStatus")

        // Section I – Travel details of worker
        var travellerName by rememberDraft(draftKey, "travellerName")
        var travellerContact by rememberDraft(draftKey, "travellerContact")
        var dateVisitOutside by rememberDraft(draftKey, "dateVisitOutside")
        var dateReturnInside by rememberDraft(draftKey, "dateReturnInside")

        FormPager(
            pageCount = 2,
            page = page,
            onPageChange = { page = it },
            finishLabel = "Save Record",
            validatePage = { p ->
                when (p) {
                    0 -> missing(
                        "Name of the contractor" to contractorName,
                        "Name of the construction site" to constructionSite,
                        "District" to district,
                        "Area" to area
                    ) ?: patientError(context, patientName, patientMobile)
                    else -> missing(
                        "1. Malaria diagnosis status" to diagnosisStatus,
                        "Specify" to (if (diagnosisStatus == "Other") otherDiagnosis else "-"),
                        "2. Treatment status" to treatmentStatus,
                        "Name of the traveller planning to visit outside Goa" to travellerName,
                        "Traveller Mobile / Name / ID" to travellerContact,
                        "Date of visit outside Goa" to fullDate(dateVisitOutside),
                        "Date of return inside Goa" to fullDate(dateReturnInside)
                    )
                }
            },
            onFinish = {
                val linkedWorker = CsvHelper.findWorker(context, patientMobile)
                val diagnosisValue = if (diagnosisStatus == "Other") withOther(diagnosisStatus, otherDiagnosis) else diagnosisStatus

                val header = "ContractorName,ConstructionSite,District,Area,PatientName,PatientMobile,PatientID,MalariaDiagnosisStatus,TreatmentStatus,TravellerName,TravellerContact,DateVisitOutsideGoa,DateReturnInsideGoa"
                val rowData = listOf(
                    contractorName, constructionSite, district, area, patientName, linkedWorker?.phone ?: "", linkedWorker?.patientId ?: "",
                    diagnosisValue, treatmentStatus,
                    travellerName, travellerContact, formatDate(dateVisitOutside), formatDate(dateReturnInside)
                ).joinToString(",") { CsvHelper.escapeCsv(it) }

                CsvHelper.saveToCsv(context, "Contractor", header, rowData)
                Toast.makeText(context, t("Contractor record saved!"), Toast.LENGTH_SHORT).show()
                Drafts.clear(context, draftKey)
                onFinish()
            },
            header = { Text(text = t("Contractor Questionnaire"), style = MaterialTheme.typography.headlineMedium) },
            footer = {
                OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { Drafts.clear(context, draftKey); formKey++ }) { Text(t("Clear form")) }
            }
        ) { p ->
            when (p) {
                0 -> {
                    Text(text = t("General & Administrative Information"), style = MaterialTheme.typography.titleMedium)
                    FormField(value = contractorName, onValueChange = { contractorName = it }, label = "Name of the contractor")
                    FormField(value = constructionSite, onValueChange = { constructionSite = it }, label = "Name of the construction site")
                    FormField(value = district, onValueChange = { district = it }, label = "District")
                    FormField(value = area, onValueChange = { area = it }, label = "Area")
                    FormField(value = patientName, onValueChange = { patientName = it }, label = "Patient Name")
                    FormField(value = patientMobile, onValueChange = { patientMobile = it }, label = "Patient ID or Mobile Number")
                }
                else -> {
                    RadioGroup(
                        title = "1. Malaria diagnosis status",
                        options = listOf("Pv", "Pf", "Pv/Pf", "Other"),
                        selected = diagnosisStatus,
                        onSelect = { diagnosisStatus = it }
                    )
                    if (diagnosisStatus == "Other") {
                        FormField(value = otherDiagnosis, onValueChange = { otherDiagnosis = it }, label = "Specify")
                    }
                    RadioGroup(
                        title = "2. Treatment status",
                        options = listOf("Treated", "Untreated"),
                        selected = treatmentStatus,
                        onSelect = { treatmentStatus = it }
                    )

                    Text(text = t("Section I – Travel details of worker (in and outside Goa)"), style = MaterialTheme.typography.titleMedium)
                    FormField(value = travellerName, onValueChange = { travellerName = it }, label = "Name of the traveller planning to visit outside Goa")
                    FormField(value = travellerContact, onValueChange = { travellerContact = it }, label = "Traveller Mobile / Name / ID")
                    DateField(value = dateVisitOutside, onValueChange = { dateVisitOutside = it }, label = "Date of visit outside Goa")
                    DateField(value = dateReturnInside, onValueChange = { dateReturnInside = it }, label = "Date of return inside Goa")
                }
            }
        }
    }
}
