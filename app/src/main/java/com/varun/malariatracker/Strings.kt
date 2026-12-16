package com.varun.malariatracker

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** App languages: stored name -> name shown in its own script. */
val LANGUAGES = linkedMapOf(
    "English" to "English",
    "Hindi" to "हिन्दी",
    "Konkani" to "कोंकणी",
    "Bengali" to "বাংলা",
    "Odia" to "ଓଡ଼ିଆ"
)

/**
 * UI language. Text is written in English in the code and passed through [t], which
 * looks it up in assets/translations.csv (columns: English, Hindi, Konkani, Bengali, Odia).
 * A missing or blank translation falls back to English. Saved answers always stay English;
 * only what is displayed is translated.
 */
object Lang {
    private const val PREFS = "app_settings"
    private const val KEY = "language"

    /** Observable, so every screen redraws as soon as the language changes. */
    var current by mutableStateOf("English")
        private set

    private var table: Map<String, Map<String, String>> = emptyMap() // language -> (English -> translation)

    fun init(context: Context) {
        current = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: "English"
        table = runCatching { load(context) }.getOrDefault(emptyMap())
    }

    /** True until a language has been chosen once (first app open). */
    fun isUnset(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) == null

    fun set(context: Context, language: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, language).apply()
        current = language
    }

    fun translate(english: String): String =
        if (current == "English") english
        else table[current]?.get(english)?.takeIf { it.isNotBlank() } ?: english

    private fun load(context: Context): Map<String, Map<String, String>> {
        val lines = context.assets.open("translations.csv").bufferedReader().readLines().filter { it.isNotBlank() }
        val header = CsvHelper.parseCsvLine(lines.first())
        val rows = lines.drop(1).map { CsvHelper.parseCsvLine(it) }
        return header.drop(1).mapIndexed { i, language ->
            language to rows.associate { it[0] to it.getOrElse(i + 1) { "" } }
        }.toMap()
    }
}

/** Translates UI text into the current language (English if no translation exists). */
fun t(english: String): String = Lang.translate(english)
