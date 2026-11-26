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
 * Labourer dashboard, shown on every login after the proforma is complete (replaces
 * the Symptoms page). Each tile opens a small form that appends one row to its CSV.
 * Tile drafts use the key "home:<patientId>:<tile>".
 */

/** Dashboard tiles: (label, route). */
val DASHBOARD_TILES = listOf(
    "↗  Exit from Goa" to "exit",
    "↘  Entry in Goa" to "entry",
    "Not Feeling Well" to "unwell",
    "Family" to "family",
    "⌂  Roommate" to "roommate",
    "⇄  Transfer Site" to "transfer"
)

@Composable
fun HomeScreen(patientId: String, patientName: String, onOpen: (route: String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = "Welcome to M3 App", style = MaterialTheme.typography.headlineMedium)
        Text(text = patientName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(text = "ID: $patientId", color = MaterialTheme.colorScheme.secondary)
        Spacer(modifier = Modifier.height(8.dp))
        DASHBOARD_TILES.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (label, route) ->
                    ElevatedCard(onClick = { onOpen(route) }, modifier = Modifier.weight(1f).height(110.dp)) {
                        Box(modifier = Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                            Text(text = label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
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

    FormPager(
        pageCount = 1,
        page = 0,
        onPageChange = {},
        finishLabel = "Submit",
        validatePage = {
            when {
                place.isBlank() -> if (exit) "Please enter where you are going" else "Please enter where you are coming from"
                date.length != 8 -> "Please enter the full date"
                location.isBlank() -> "Please capture the device location"
                else -> null
            }
        },
        onFinish = {
            saveEntry(
                context, "Movements", CsvHelper.MOVEMENTS_HEADER,
                entryPrefix(patientId) + listOf(if (exit) "EXIT" else "ENTRY", place, formatDate(date), location)
            )
            Drafts.clear(context, draftKey)
            Toast.makeText(context, "Saved!", Toast.LENGTH_SHORT).show()
            onDone()
        },
        header = { Text(text = if (exit) "Exit from Goa" else "Entry in Goa", style = MaterialTheme.typography.headlineMedium) }
    ) {
        FormField(value = place, onValueChange = { place = it }, label = if (exit) "Where are you going?" else "Where are you coming from?")
        DateField(value = date, onValueChange = { date = it }, label = if (exit) "Departure date" else "Arrival date")
        Text(text = "Current location", style = MaterialTheme.typography.bodyLarge)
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
            when {
                name.isBlank() -> "Please enter the name"
                family && relationship.isBlank() -> "Please select the relationship"
                age.isBlank() -> "Please enter the age"
                else -> null
            }
        },
        onFinish = {
            val values = if (family) listOf(name, withOther(relationship, if (relationship == "Other") otherRelationship else ""), age)
            else listOf(name, age)
            saveEntry(context, file, if (family) CsvHelper.FAMILY_HEADER else CsvHelper.ROOMMATES_HEADER, entryPrefix(patientId) + values)
            Drafts.clear(context, draftKey)
            name = ""; relationship = ""; otherRelationship = ""; age = ""
            saved = CsvHelper.readRows(context, file, 2, patientId)
            Toast.makeText(context, "Added!", Toast.LENGTH_SHORT).show()
        },
        header = {
            Text(text = if (family) "Family" else "Roommate", style = MaterialTheme.typography.headlineMedium)
            if (saved.isNotEmpty()) {
                Text(text = "Added so far", style = MaterialTheme.typography.titleMedium)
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

private val WHO_UNWELL = listOf("Self", "Family", "Roommate")
private val UNWELL_SYMPTOMS = listOf("Fever", "Chills", "Headache", "Sweating", "Body ache", "Nausea / vomiting", "Weakness / fatigue")

@Composable
fun UnwellScreen(patientId: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val draftKey = "home:$patientId:unwell"
    var who by rememberDraftSet(draftKey, "who")
    var symptoms by rememberDraftSet(draftKey, "symptoms")
    var location by rememberDraft(draftKey, "location")

    FormPager(
        pageCount = 1,
        page = 0,
        onPageChange = {},
        finishLabel = "Submit",
        validatePage = {
            when {
                who.isEmpty() -> "Please select who is feeling unwell"
                symptoms.isEmpty() -> "Please select at least one symptom"
                location.isBlank() -> "Please capture the device location"
                else -> null
            }
        },
        onFinish = {
            saveEntry(
                context, "Unwell", CsvHelper.UNWELL_HEADER,
                entryPrefix(patientId) + listOf(joinInOrder(WHO_UNWELL, who), joinInOrder(UNWELL_SYMPTOMS, symptoms), location)
            )
            Drafts.clear(context, draftKey)
            Toast.makeText(context, "Saved!", Toast.LENGTH_SHORT).show()
            onDone()
        },
        header = { Text(text = "Not Feeling Well", style = MaterialTheme.typography.headlineMedium) }
    ) {
        CheckboxGroup(title = "Who is feeling unwell?", options = WHO_UNWELL, selected = who, onToggle = { o, on -> who = who.toggle(o, on) })
        CheckboxGroup(title = "Select symptoms", options = UNWELL_SYMPTOMS, selected = symptoms, onToggle = { o, on -> symptoms = symptoms.toggle(o, on) })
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
        validatePage = {
            when {
                site.isBlank() -> "Please enter the new site name"
                location.isBlank() -> "Please capture the device location"
                else -> null
            }
        },
        onFinish = {
            saveEntry(context, "SiteTransfers", CsvHelper.SITE_TRANSFERS_HEADER, entryPrefix(patientId) + listOf(site, location))
            // Column 2 of Demographics.csv is ConstructionSite.
            CsvHelper.updateField(context, "Demographics", patientId, 2, site)
            Drafts.clear(context, draftKey)
            Toast.makeText(context, "Site updated!", Toast.LENGTH_SHORT).show()
            onDone()
        },
        header = { Text(text = "Transfer Site", style = MaterialTheme.typography.headlineMedium) }
    ) {
        Text(text = "New site details", style = MaterialTheme.typography.titleMedium)
        FormField(value = site, onValueChange = { site = it }, label = "Site Name")
        Text(text = "Current location", style = MaterialTheme.typography.bodyLarge)
        LocationCapture(value = location, onCaptured = { location = it })
    }
}
