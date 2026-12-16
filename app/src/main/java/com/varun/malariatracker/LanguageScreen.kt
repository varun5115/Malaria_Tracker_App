package com.varun.malariatracker

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** "Choose your language": shown on first open and from the 🌐 button. The choice is saved. */
@Composable
fun LanguageScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = "🌐", style = MaterialTheme.typography.displayMedium)
        Text(text = t("Choose your language"), style = MaterialTheme.typography.headlineMedium)
        Text(text = t("Select your preferred language"), color = MaterialTheme.colorScheme.secondary)
        Spacer(modifier = Modifier.height(8.dp))
        LANGUAGES.forEach { (language, native) ->
            val selected = Lang.current == language
            OutlinedCard(
                onClick = { Lang.set(context, language); onDone() },
                modifier = Modifier.fillMaxWidth(),
                colors = if (selected) CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                else CardDefaults.outlinedCardColors()
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(text = native, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (selected) Text("✓", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/** Small button showing the current language; opens the language chooser. */
@Composable
fun LanguageButton(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) { Text("🌐  " + (LANGUAGES[Lang.current] ?: Lang.current)) }
}
