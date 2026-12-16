package com.varun.malariatracker

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType

/**
 * Labourer dashboard, shown on every login after the proforma is complete. Each tile
 * opens a small form that appends one row to its CSV. Tile drafts use the key
 * "home:<patientId>:<tile>". Symptoms are reported only through Not Feeling Well.
 */

/** Dashboard tiles: (emoji, label, route). */
val DASHBOARD_TILES = listOf(
    Triple("🚶", "Exit from Goa", "exit"),
    Triple("🏠", "Entry in Goa", "entry"),
    Triple("🤒", "Not Feeling Well", "unwell"),
    Triple("👨‍👩‍👧", "Family", "family"),
    Triple("🧑‍🤝‍🧑", "Roommate", "roommate"),
    Triple("🏗️", "Transfer Site", "transfer")
)

@Composable
fun HomeScreen(patientId: String, patientName: String, onLanguage: () -> Unit, onOpen: (route: String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = t("Welcome to M3 App"), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            LanguageButton(onLanguage)
        }
        Text(text = patientName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(text = t("Patient ID") + ": $patientId", color = MaterialTheme.colorScheme.secondary)
        Spacer(modifier = Modifier.height(8.dp))
        DASHBOARD_TILES.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (emoji, label, route) ->
                    ElevatedCard(onClick = { onOpen(route) }, modifier = Modifier.weight(1f).height(130.dp)) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(text = emoji, style = MaterialTheme.typography.displaySmall)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = t(label), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

private fun entryPrefix(patientId: String): List<String> {
    val ts = System.currentTimeMillis()
    return listOf("${patientId}_$ts", ts.toString(), patientId)
}

private fun saveEntry(context: Context, file: String, header: String, values: List<String>) {
    CsvHelper.saveToCsv(context, file, header, values.joinToString(",") { CsvHelper.escapeCsv(it) })
}

/** Exit from Goa (exit = true) or Entry in Goa (exit = false). */
@Composable
fun MovementScreen(exit: Boolean, patientId: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val draftKey = "home:$patientId:" + if (exit) "exit" else "entry"
    var place by rememberDraft(draftKey, "place")
    var date by rememberDraft(draftKey, "date")
    var location by rememberDraft(draftKey, "location")
    val placeLabel = if (exit) "Where are you going?" else "Where are you coming from?"
    val dateLabel = if (exit) "Departure date" else "Arrival date"

    FormPager(
        pageCount = 1,
        page = 0,
        onPageChange = {},
        finishLabel = "Submit",
        validatePage = { missing(placeLabel to place, dateLabel to fullDate(date), "Current location" to location) },
        onFinish = {
            saveEntry(
                context, "Movements", CsvHelper.MOVEMENTS_HEADER,
                entryPrefix(patientId) + listOf(if (exit) "EXIT" else "ENTRY", place, formatDate(date), location)
            )
            Drafts.clear(context, draftKey)
            Toast.makeText(context, t("Saved!"), Toast.LENGTH_SHORT).show()
            onDone()
        },
        header = { Text(text = (if (exit) "🚶  " + t("Exit from Goa") else "🏠  " + t("Entry in Goa")), style = MaterialTheme.typography.headlineMedium) }
    ) {
        FormField(value = place, onValueChange = { place = it }, label = placeLabel)
        DateField(value = date, onValueChange = { date = it }, label = dateLabel)
        Text(text = fieldLabel("Current location", true), style = MaterialTheme.typography.bodyLarge)
        LocationCapture(value = location, onCaptured = { location = it })
    }
}

private val RELATIONSHIPS = listOf("Spouse", "Child", "Parent", "Sibling", "Other")

/** Family members (family = true) or roommates (family = false): list of those added + an add form. */
@Composable
fun PeopleScreen(family: Boolean, patientId: String) {
    val context = LocalContext.current
    val file = if (family) "Family" else "Roommates"
    val draftKey = "home:$patientId:$file"
    var name by rememberDraft(draftKey, "name")
    var relationship by rememberDraft(draftKey, "relationship")
    var otherRelationship by rememberDraft(draftKey, "otherRelationship")
    var age by rememberDraft(draftKey, "age")
    var saved by remember { mutableStateOf(CsvHelper.readRows(context, file, 2, patientId)) }

    FormPager(
        pageCount = 1,
        page = 0,
        onPageChange = {},
        finishLabel = if (family) "Add family member" else "Add roommate",
        validatePage = {
            missing(
                "Name" to name,
                "Relationship" to (if (family) relationship else "-"),
                "Specify relationship" to (if (family && relationship == "Other") otherRelationship else "-"),
                "Age" to age
            )
        },
        onFinish = {
            val values = if (family) listOf(name, withOther(relationship, if (relationship == "Other") otherRelationship else ""), age)
            else listOf(name, age)
            saveEntry(context, file, if (family) CsvHelper.FAMILY_HEADER else CsvHelper.ROOMMATES_HEADER, entryPrefix(patientId) + values)
            Drafts.clear(context, draftKey)
            name = ""; relationship = ""; otherRelationship = ""; age = ""
            saved = CsvHelper.readRows(context, file, 2, patientId)
            Toast.makeText(context, t("Added!"), Toast.LENGTH_SHORT).show()
        },
        header = {
            Text(text = if (family) "👨‍👩‍👧  " + t("Family") else "🧑‍🤝‍🧑  " + t("Roommate"), style = MaterialTheme.typography.headlineMedium)
            if (saved.isNotEmpty()) {
                Text(text = t("Added so far"), style = MaterialTheme.typography.titleMedium)
                saved.forEach { r ->
                    // Family: Name, Relationship, Age; Roommates: Name, Age (after EntryID, Timestamp, PatientID).
                    val details = r.drop(3)
                    Text(text = "• " + details.first() + " (" + details.drop(1).joinToString(", ") + ")")
                }
                HorizontalDivider()
            }
        }
    ) {
        FormField(value = name, onValueChange = { name = it }, label = "Name")
        if (family) {
            LabeledDropdown(label = "Relationship", options = RELATIONSHIPS, selected = relationship, onSelect = { relationship = it })
            if (relationship == "Other") {
                FormField(value = otherRelationship, onValueChange = { otherRelationship = it }, label = "Specify relationship")
            }
        }
        FormField(value = age, onValueChange = { age = it }, label = "Age", keyboardType = KeyboardType.Number)
    }
}

private val FEVER_SYMPTOMS = listOf("Chills/shivering", "Headache", "Sweating", "Body ache", "Nausea/vomiting", "Weakness/fatigue", "No other symptoms")

/**
 * Not Feeling Well: the only place symptoms are reported (proforma Section III).
 * "Who" offers Family / Roommate only once such people have been added. Questions 2–7
 * are shown, and saved, only when the answer to "fever today" is Yes.
 */
@Composable
fun UnwellScreen(patientId: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val draftKey = "home:$patientId:unwell"
    val whoOptions = remember {
        listOfNotNull(
            "Self",
            "Family".takeIf { CsvHelper.readRows(context, "Family", 2, patientId).isNotEmpty() },
            "Roommate".takeIf { CsvHelper.readRows(context, "Roommates", 2, patientId).isNotEmpty() }
        )
    }
    var who by rememberDraft(draftKey, "who", "Self")
    var feverToday by rememberDraft(draftKey, "fever")
    var temperature by rememberDraft(draftKey, "temperature")
    var feverDuration by rememberDraft(draftKey, "duration")
    var symptoms by rememberDraftSet(draftKey, "symptoms")
    var onset by rememberDraft(draftKey, "onset")
    var breathing by rememberDraft(draftKey, "breathing")
    var testing by rememberDraft(draftKey, "testing")
    var location by rememberDraft(draftKey, "location")
    val fever = feverToday == "Yes"

    FormPager(
        pageCount = 1,
        page = 0,
        onPageChange = {},
        finishLabel = "Submit",
        validatePage = {
            missing("Who is feeling unwell?" to who, "1. Do you have fever today?" to feverToday)
                ?: (if (fever) missing(
                    "3. Duration of fever" to feverDuration,
                    "4. Associated Symptoms" to symptoms,
                    "5. Time of onset of current illness (date)" to fullDate(onset),
                    "6. Any breathing difficulty, chest pain or confusion?" to breathing,
                    "7. Are you able to go for testing to the health centre today if advised?" to testing
                ) else null)
                ?: missing("Current location" to location)
        },
        onFinish = {
            // Answers to hidden questions are saved blank, never stale.
            fun ifFever(v: String) = if (fever) v else ""
            saveEntry(
                context, "Unwell", CsvHelper.UNWELL_HEADER,
                entryPrefix(patientId) + listOf(
                    who, feverToday, ifFever(temperature), ifFever(feverDuration),
                    ifFever(joinInOrder(FEVER_SYMPTOMS, symptoms)), ifFever(formatDate(onset)),
                    ifFever(breathing), ifFever(testing), location
                )
            )
            Drafts.clear(context, draftKey)
            Toast.makeText(context, t("Saved!"), Toast.LENGTH_SHORT).show()
            onDone()
        },
        header = { Text(text = "🤒  " + t("Not Feeling Well"), style = MaterialTheme.typography.headlineMedium) }
    ) {
        RadioGroup(title = "Who is feeling unwell?", options = whoOptions, selected = who, onSelect = { who = it })
        RadioGroup(title = "1. Do you have fever today?", options = listOf("Yes", "No", "Not sure"), selected = feverToday, onSelect = { feverToday = it })
        if (fever) {
            FormField(value = temperature, onValueChange = { temperature = it }, label = "2. Measured temperature (if known)", keyboardType = KeyboardType.Decimal, required = false)
            RadioGroup(
                title = "3. Duration of fever",
                options = listOf("24 hours", "1–3 days", "More than 3 days", "Not required"),
                selected = feverDuration,
                onSelect = { feverDuration = it }
            )
            CheckboxGroup(title = "4. Associated Symptoms", options = FEVER_SYMPTOMS, selected = symptoms, onToggle = { o, on -> symptoms = symptoms.toggle(o, on) })
            DateField(value = onset, onValueChange = { onset = it }, label = "5. Time of onset of current illness (date)")
            RadioGroup(title = "6. Any breathing difficulty, chest pain or confusion?", options = listOf("Yes", "No"), selected = breathing, onSelect = { breathing = it })
            RadioGroup(
                title = "7. Are you able to go for testing to the health centre today if advised?",
                options = listOf("Yes", "No", "Not required"),
                selected = testing,
                onSelect = { testing = it }
            )
        }
        Text(text = fieldLabel("Current location", true), style = MaterialTheme.typography.bodyLarge)
        LocationCapture(value = location, onCaptured = { location = it })
    }
}

/** Transfer Site: logs the move and updates the worker's recorded construction site. */
@Composable
fun TransferSiteScreen(patientId: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val draftKey = "home:$patientId:transfer"
    var site by rememberDraft(draftKey, "site")
    var location by rememberDraft(draftKey, "location")

    FormPager(
        pageCount = 1,
        page = 0,
        onPageChange = {},
        finishLabel = "Submit",
        validatePage = { missing("Site Name" to site, "Current location" to location) },
        onFinish = {
            saveEntry(context, "SiteTransfers", CsvHelper.SITE_TRANSFERS_HEADER, entryPrefix(patientId) + listOf(site, location))
            // Column 2 of Demographics.csv is ConstructionSite.
            CsvHelper.updateField(context, "Demographics", patientId, 2, site)
            Drafts.clear(context, draftKey)
            Toast.makeText(context, t("Site updated!"), Toast.LENGTH_SHORT).show()
            onDone()
        },
        header = { Text(text = "🏗️  " + t("Transfer Site"), style = MaterialTheme.typography.headlineMedium) }
    ) {
        Text(text = t("New site details"), style = MaterialTheme.typography.titleMedium)
        FormField(value = site, onValueChange = { site = it }, label = "Site Name")
        Text(text = fieldLabel("Current location", true), style = MaterialTheme.typography.bodyLarge)
        LocationCapture(value = location, onCaptured = { location = it })
    }
}
