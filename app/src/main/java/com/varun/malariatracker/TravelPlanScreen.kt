package com.varun.malariatracker

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

/**
 * Section V – travel outside Goa, in two parts:
 *   V-A planned travel (page 0) and V-B previous travel in the past 3 months (page 1).
 * The row is kept in the draft and written to TravelPlan.csv when the proforma is completed.
 */
@Composable
fun TravelPlanScreen(draftKey: String, patientId: String, patientName: String, onNavigateNext: () -> Unit) {
    val context = LocalContext.current
    var page by rememberDraftPage(draftKey, "plan.page")

    // V-A: planned travel
    var planningToTravel by rememberDraft(draftKey, "plan.planning")
    var plannedDeparture by rememberDraft(draftKey, "plan.plannedDeparture")
    var plannedReturn by rememberDraft(draftKey, "plan.plannedReturn")
    var plannedPlaces by rememberDraft(draftKey, "plan.plannedPlaces")

    // V-B: previous travel
    var travelledPast3Months by rememberDraft(draftKey, "plan.travelledPast")
    var pastDeparture by rememberDraft(draftKey, "plan.pastDeparture")
    var pastReturn by rememberDraft(draftKey, "plan.pastReturn")
    var pastPlaces by rememberDraft(draftKey, "plan.pastPlaces")
    var feverOrMalaria by rememberDraft(draftKey, "plan.fever")
    var treatmentGiven by rememberDraft(draftKey, "plan.treatment")
    var courseCompleted by rememberDraft(draftKey, "plan.courseCompleted")
    var placeOfTreatment by rememberDraft(draftKey, "plan.placeOfTreatment")

    FormPager(
        pageCount = 2,
        page = page,
        onPageChange = { page = it },
        finishLabel = "Continue",
        onFinish = {
            // Answers to hidden questions are saved blank.
            val planning = planningToTravel == "Yes"
            val travelled = travelledPast3Months == "Yes"
            val fever = travelled && feverOrMalaria == "Yes"
            val treated = fever && treatmentGiven == "Yes"
            val rowData = listOf(
                patientId,
                planningToTravel,
                if (planning) formatDate(plannedDeparture) else "",
                if (planning) formatDate(plannedReturn) else "",
                if (planning) plannedPlaces else "",
                travelledPast3Months,
                if (travelled) formatDate(pastDeparture) else "",
                if (travelled) formatDate(pastReturn) else "",
                if (travelled) pastPlaces else "",
                if (travelled) feverOrMalaria else "",
                if (fever) treatmentGiven else "",
                if (treated) courseCompleted else "",
                if (treated) placeOfTreatment else ""
            ).joinToString(",") { CsvHelper.escapeCsv(it) }
            Drafts.put(context, draftKey, "row:TravelPlan", rowData)
            onNavigateNext()
        },
        header = {
            Text(text = "Section V – Travel outside Goa", style = MaterialTheme.typography.headlineMedium)
            Text(text = "Patient: $patientName", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(text = "ID: $patientId", color = MaterialTheme.colorScheme.secondary)
        }
    ) { p ->
        when (p) {
            0 -> {
                Text(text = "Section V-A: Planned Travel Outside Goa", style = MaterialTheme.typography.titleMedium)
                RadioGroup(
                    title = "Are you planning to travel outside Goa?",
                    options = listOf("Yes", "No"),
                    selected = planningToTravel,
                    onSelect = { planningToTravel = it }
                )
                if (planningToTravel == "Yes") {
                    DateField(value = plannedDeparture, onValueChange = { plannedDeparture = it }, label = "If yes, what is your planned date of departure?")
                    DateField(value = plannedReturn, onValueChange = { plannedReturn = it }, label = "What is your expected date of return to Goa?")
                    FormField(value = plannedPlaces, onValueChange = { plannedPlaces = it }, label = "Which place(s)/district(s)/state(s) are you planning to visit?")
                }
            }
            else -> {
                Text(text = "Section V-B: Previous Travel Outside Goa", style = MaterialTheme.typography.titleMedium)
                RadioGroup(
                    title = "Have you travelled outside Goa in the past 3 months?",
                    options = listOf("Yes", "No"),
                    selected = travelledPast3Months,
                    onSelect = { travelledPast3Months = it }
                )
                if (travelledPast3Months == "Yes") {
                    DateField(value = pastDeparture, onValueChange = { pastDeparture = it }, label = "If yes, what was your date of departure?")
                    DateField(value = pastReturn, onValueChange = { pastReturn = it }, label = "What was your date of return to Goa?")
                    FormField(value = pastPlaces, onValueChange = { pastPlaces = it }, label = "Which place(s)/district(s)/state(s) did you visit?")
                    RadioGroup(
                        title = "During this travel, did you experience fever or receive a malaria diagnosis?",
                        options = listOf("Yes", "No"),
                        selected = feverOrMalaria,
                        onSelect = { feverOrMalaria = it }
                    )
                    if (feverOrMalaria == "Yes") {
                        RadioGroup(
                            title = "If yes, did you receive treatment?",
                            options = listOf("Yes", "No"),
                            selected = treatmentGiven,
                            onSelect = { treatmentGiven = it }
                        )
                        if (treatmentGiven == "Yes") {
                            RadioGroup(
                                title = "If treatment was given, did you complete the prescribed course?",
                                options = listOf("Yes", "No"),
                                selected = courseCompleted,
                                onSelect = { courseCompleted = it }
                            )
                            FormField(value = placeOfTreatment, onValueChange = { placeOfTreatment = it }, label = "Where did you receive treatment?")
                        }
                    }
                }
            }
        }
    }
}
