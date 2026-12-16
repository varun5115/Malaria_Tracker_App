package com.varun.malariatracker

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

// Shared option lists pulled from the questionnaire. These are placeholders for the
// dropdowns whose real values sir will share later (addresses, names, sites, etc.).
val HEALTH_CENTRES = listOf("UHC Panaji", "PHC Candolim", "UHC Margao", "PHC Cortalim")
// Professional roles — the display label is also the value stored in Professionals.csv "Role".
val PROFESSIONAL_ROLES = listOf("Clinician", "Pathology", "Health Worker", "Research Lab", "Contractor")
val RESEARCH_LABS = listOf("NIMR", "Goa University")
val PARASITE_SPECIES = listOf("P. falciparum", "P. vivax", "Mixed (Pf + Pv)", "Other")

/**
 * Read-only dropdown built on the same manual DropdownMenu + transparent IconButton
 * overlay pattern already used in DemographicsScreen, so it compiles cleanly on this
 * Compose BOM and stays visually consistent with the existing screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabeledDropdown(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    required: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = t(selected),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(fieldLabel(label, required)) },
            trailingIcon = { TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth()
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { opt ->
                DropdownMenuItem(text = { Text(t(opt)) }, onClick = { onSelect(opt); expanded = false })
            }
        }
        IconButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.matchParentSize()) {}
    }
}

/**
 * Single-line text field used across the forms. The keyboard's action key is "Next",
 * which moves to the following field.
 */
@Composable
fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
    required: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(fieldLabel(label, required)) },
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * Date field: the user types digits only and the slashes appear automatically
 * (DD/MM/YYYY). The value passed in and out is digits only; use [formatDate] when saving.
 */
@Composable
fun DateField(value: String, onValueChange: (String) -> Unit, label: String, enabled: Boolean = true, required: Boolean = true) {
    OutlinedTextField(
        value = value.filter(Char::isDigit).take(8),
        // Keystrokes that could not lead to a real date are ignored.
        onValueChange = { new -> new.filter(Char::isDigit).take(8).let { if (isValidDatePrefix(it)) onValueChange(it) } },
        label = { Text(fieldLabel(label, required)) },
        placeholder = { Text("DD/MM/YYYY") },
        enabled = enabled,
        singleLine = true,
        visualTransformation = DateVisualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * True if these DDMMYYYY digits (possibly incomplete) can still become a real date
 * between 1900 and 2100, e.g. "3" and "3104" are not ("31/04" does not exist).
 */
fun isValidDatePrefix(digits: String): Boolean {
    val d = digits.map { it - '0' }
    if (d.isEmpty()) return true
    if (d[0] > 3) return false
    if (d.size >= 2) {
        val day = d[0] * 10 + d[1]
        if (day !in 1..31) return false
        if (d.size >= 3 && d[2] > 1) return false
        if (d.size >= 4) {
            val month = d[2] * 10 + d[3]
            if (month !in 1..12) return false
            val maxDay = when (month) { 2 -> 29; 4, 6, 9, 11 -> 30; else -> 31 }
            if (day > maxDay) return false
        }
    }
    if (d.size > 4) {
        val yearPrefix = digits.substring(4)
        if ((1900..2100).none { it.toString().startsWith(yearPrefix) }) return false
    }
    if (d.size == 8) {
        return runCatching { java.time.LocalDate.of(digits.substring(4).toInt(), d[2] * 10 + d[3], d[0] * 10 + d[1]) }.isSuccess
    }
    return true
}

/** "15081990" -> "15/08/1990". Partial input is formatted as far as it goes. */
fun formatDate(digits: String): String {
    val d = digits.filter(Char::isDigit).take(8)
    return buildString {
        d.forEachIndexed { i, c ->
            append(c)
            if ((i == 1 || i == 3) && i < d.length - 1) append('/')
        }
    }
}

/** Shows "1508199" as "15/08/199" while typing; the cursor mapping skips the inserted slashes. */
private object DateVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        val out = buildString {
            digits.forEachIndexed { i, c ->
                append(c)
                if (i == 1 || i == 3) append('/')
            }
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = when {
                offset <= 1 -> offset
                offset <= 3 -> offset + 1
                else -> offset + 2
            }

            override fun transformedToOriginal(offset: Int): Int = when {
                offset <= 2 -> offset
                offset <= 5 -> offset - 1
                else -> offset - 2
            }.coerceIn(0, digits.length)
        }
        return TransformedText(AnnotatedString(out), mapping)
    }
}

/** Masked password field. */
@Composable
fun PasswordField(value: String, onValueChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(fieldLabel(label, true)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Rule for a newly created password; returns the error to show, or null if acceptable. */
fun passwordError(password: String, confirm: String): String? = when {
    password.length < 4 -> t("Password must be at least 4 characters")
    password != confirm -> t("Passwords do not match")
    else -> null
}

/** Single-choice question rendered as a vertical group of radio buttons. */
@Composable
fun RadioGroup(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    enabled: Boolean = true,
    required: Boolean = true
) {
    Text(text = fieldLabel(title, required), style = MaterialTheme.typography.bodyLarge)
    Column(modifier = Modifier.selectableGroup()) {
        options.forEach { opt ->
            // The whole row is tappable, not just the small radio circle.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = selected == opt, onClick = { onSelect(opt) }, enabled = enabled, role = Role.RadioButton)
            ) {
                RadioButton(selected = selected == opt, onClick = null, enabled = enabled)
                Text(t(opt), modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp))
            }
        }
    }
}

/**
 * Multi-choice question rendered as checkboxes. Selection is held as an immutable
 * Set<String> so the caller can back it with rememberSaveable (a Set survives
 * rotation / process death, unlike a SnapshotStateMap).
 */
@Composable
fun CheckboxGroup(
    title: String,
    options: List<String>,
    selected: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    enabled: Boolean = true,
    required: Boolean = true
) {
    Text(text = fieldLabel(title, required), style = MaterialTheme.typography.bodyLarge)
    options.forEach { opt ->
        // The whole row is tappable, not just the small checkbox.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = opt in selected, onValueChange = { onToggle(opt, it) }, enabled = enabled, role = Role.Checkbox)
        ) {
            Checkbox(checked = opt in selected, onCheckedChange = null, enabled = enabled)
            Text(t(opt), modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp))
        }
    }
}

/**
 * Field label in the current language, marked " *" when required or "(optional)" when not,
 * so every form shows clearly what must be filled in.
 */
fun fieldLabel(label: String, required: Boolean): String {
    val text = t(label)
    return when {
        required -> "$text *"
        // Labels that already say they are optional ("if known", "if applicable") get no extra tag.
        listOf("optional", "if known", "if applicable").any { label.contains(it, ignoreCase = true) } -> text
        else -> "$text " + t("(optional)")
    }
}

/**
 * Returns "Please answer: <label>" for the first field whose value is empty (blank text,
 * empty selection, or null), or null when all are filled. Pass only the questions that
 * are currently visible and required.
 */
fun missing(vararg fields: Pair<String, Any?>): String? {
    val label = fields.firstOrNull { (_, v) ->
        when (v) {
            null -> true
            is String -> v.isBlank()
            is Collection<*> -> v.isEmpty()
            else -> false
        }
    }?.first ?: return null
    return t("Please answer") + ": " + t(label)
}

/** A date counts as answered only when all 8 digits are entered. */
fun fullDate(digits: String): String = if (digits.length == 8) digits else ""

/** Returns a new set with [item] added or removed — convenient for checkbox toggles. */
fun Set<String>.toggle(item: String, on: Boolean): Set<String> =
    if (on) this + item else this - item

/** CSV-safe "; "-joined string of selected options. */
fun Set<String>.joined(): String = joinToString("; ")

/** Joins the ticked options in the order they appear on screen. */
fun joinInOrder(options: List<String>, selected: Set<String>): String =
    options.filter { it in selected }.joinToString("; ")

/**
 * Splits a long form into pages so less scrolling is needed and fewer fields sit
 * behind the keyboard. Handles Next / Previous, the phone's Back button between
 * pages, per-page validation, and scrolling to the top of each new page.
 *
 * [validatePage] returns an error message to block moving on, or null to allow it.
 */
@Composable
fun FormPager(
    pageCount: Int,
    page: Int,
    onPageChange: (Int) -> Unit,
    finishLabel: String,
    onFinish: () -> Unit,
    validatePage: (Int) -> String? = { null },
    nextLabel: (Int) -> String = { "Next" },
    onPageComplete: (Int) -> Unit = {},
    header: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.(Int) -> Unit
) {
    val context = LocalContext.current
    // A drafted page index can point past the end if the page count has since shrunk.
    val page = page.coerceIn(0, pageCount - 1)
    val scroll = rememberScrollState()
    LaunchedEffect(page) { scroll.scrollTo(0) }
    // Back steps to the previous page before it leaves the screen.
    BackHandler(enabled = page > 0) { onPageChange(page - 1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        header()
        if (pageCount > 1) {
            Text(
                text = t("Page") + " ${page + 1} / $pageCount",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        content(page)

        Spacer(modifier = Modifier.height(16.dp))

        val isLast = page >= pageCount - 1
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val error = validatePage(page)
                when {
                    error != null -> Toast.makeText(context, t(error), Toast.LENGTH_SHORT).show()
                    isLast -> onFinish()
                    else -> {
                        onPageComplete(page)
                        onPageChange(page + 1)
                    }
                }
            }
        ) {
            Text(t(if (isLast) finishLabel else nextLabel(page)))
        }
        if (page > 0) {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { onPageChange(page - 1) }) {
                Text(t("Previous"))
            }
        }
        footer()
    }
}

/**
 * Combines a "main" value with an optional free-text "Other" specification, e.g.
 * "Mixed (Pf + Pv)" or "Other (some text)". Keeps the empty case clean.
 */
fun withOther(main: String, otherText: String): String =
    if (otherText.isNotBlank()) {
        if (main.isBlank()) otherText else "$main ($otherText)"
    } else main

// ---- Identifier-field validation (phone is the login key, so it matters most) ----

/** Strips whitespace so accidental spaces don't break equality/lookup. */
fun cleanPhone(raw: String): String = raw.filter { !it.isWhitespace() }

/** Exactly 10 digits after removing whitespace. */
fun isValidPhone(raw: String): Boolean =
    cleanPhone(raw).let { it.length == 10 && it.all(Char::isDigit) }

/**
 * Validates the patient fields on professional forms: a name, and a Patient ID or mobile
 * that belongs to a registered worker. Returns the error to show, or null if valid.
 */
fun patientError(context: Context, name: String, idOrMobile: String): String? = when {
    name.isBlank() -> t("Please fill in Patient Name")
    idOrMobile.isBlank() -> t("Enter the patient's ID or mobile number")
    CsvHelper.findWorker(context, idOrMobile) == null -> t("No registered worker with this ID or mobile number")
    else -> null
}

/** Exactly 12 digits after removing whitespace (Aadhaar). */
fun isValidAadhaar(raw: String): Boolean =
    raw.filter { !it.isWhitespace() }.let { it.length == 12 && it.all(Char::isDigit) }
