package com.varun.malariatracker

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/**
 * Captures the device location automatically when shown, and calls [onCaptured] with "lat,lng".
 * Asks for the location permission if needed. If Android has stopped showing the permission
 * popup (the user denied it before), it offers a button to the app's settings page instead,
 * and captures as soon as the user comes back with the permission granted.
 */
@Composable
fun LocationCapture(value: String, onCaptured: (String) -> Unit) {
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var blocked by remember { mutableStateOf(false) } // permission denied and popup no longer shown

    fun capture() {
        busy = true
        error = ""
        readLocation(context) { loc, problem ->
            busy = false
            if (loc != null) onCaptured(loc) else error = problem
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) {
            blocked = false
            capture()
        } else {
            // No rationale after a denial means Android will not show the popup again.
            val activity = context.findActivity()
            blocked = activity != null && LOCATION_PERMISSIONS.none { activity.shouldShowRequestPermissionRationale(it) }
            error = t("Location permission is required to continue.")
        }
    }

    fun start() {
        if (hasLocationPermission(context)) capture() else launcher.launch(LOCATION_PERMISSIONS)
    }

    // Automatic: capture once when the field first appears without a value.
    LaunchedEffect(Unit) { if (value.isBlank()) start() }

    // Coming back from the settings page with the permission granted captures right away.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && blocked && hasLocationPermission(context)) {
                blocked = false
                capture()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    when {
        busy -> Text("⏳  " + t("Getting your location…"), color = MaterialTheme.colorScheme.secondary)
        value.isNotBlank() -> Text("✅  " + t("Location captured") + ": $value", color = MaterialTheme.colorScheme.primary)
        error.isNotBlank() -> Text("⚠️  $error", color = MaterialTheme.colorScheme.error)
    }
    if (!busy) {
        if (blocked) {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            }) { Text("⚙️  " + t("Location permission is off. Open Settings")) }
        } else if (value.isBlank() || error.isNotBlank()) {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { start() }) { Text("◎  " + t("Try again")) }
        }
    }
}

fun hasLocationPermission(context: Context): Boolean =
    LOCATION_PERMISSIONS.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@SuppressLint("MissingPermission") // checked by hasLocationPermission before this is called
private fun readLocation(context: Context, onResult: (location: String?, problem: String) -> Unit) {
    val lm = context.getSystemService(LocationManager::class.java)
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
    }
    val provider = candidates.firstOrNull { lm.allProviders.contains(it) && lm.isProviderEnabled(it) }
    if (provider == null) {
        onResult(null, t("Please turn on location (GPS) and try again"))
        return
    }
    lm.getCurrentLocation(provider, null, context.mainExecutor) { loc ->
        if (loc == null) onResult(null, t("Couldn't get location. Please try again."))
        else onResult(String.format(java.util.Locale.US, "%.6f,%.6f", loc.latitude, loc.longitude), "")
    }
}
