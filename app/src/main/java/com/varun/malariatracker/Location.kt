package com.varun.malariatracker

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/**
 * "Capture device location" button. On success calls [onCaptured] with "lat,lng".
 * Asks for the location permission first; a denial shows a message and the button
 * can be tapped again to retry.
 */
@Composable
fun LocationCapture(value: String, onCaptured: (String) -> Unit) {
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }

    fun capture() {
        busy = true
        readLocation(context) { loc ->
            busy = false
            if (loc != null) onCaptured(loc)
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        denied = result.values.none { it }
        if (!denied) capture()
    }

    OutlinedButton(
        modifier = Modifier.fillMaxWidth(),
        enabled = !busy,
        onClick = {
            if (hasLocationPermission(context)) capture()
            else launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    ) {
        Text(if (busy) "Capturing location…" else if (value.isBlank()) "◎  Capture device location" else "◎  Capture again")
    }
    when {
        value.isNotBlank() -> Text("Location captured: $value", color = MaterialTheme.colorScheme.primary)
        denied -> Text(
            "Location permission is required. Tap the button to allow it, or enable it in the phone's Settings.",
            color = MaterialTheme.colorScheme.error
        )
    }
}

private fun hasLocationPermission(context: Context): Boolean =
    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

@SuppressLint("MissingPermission") // checked by hasLocationPermission before this is called
private fun readLocation(context: Context, onResult: (String?) -> Unit) {
    val lm = context.getSystemService(LocationManager::class.java)
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
    }
    val provider = candidates.firstOrNull { lm.allProviders.contains(it) && lm.isProviderEnabled(it) }
    if (provider == null) {
        Toast.makeText(context, "Please turn on location (GPS) and try again", Toast.LENGTH_LONG).show()
        onResult(null)
        return
    }
    lm.getCurrentLocation(provider, null, context.mainExecutor) { loc ->
        if (loc == null) {
            Toast.makeText(context, "Couldn't get location. Please try again.", Toast.LENGTH_SHORT).show()
            onResult(null)
        } else {
            onResult(String.format(java.util.Locale.US, "%.6f,%.6f", loc.latitude, loc.longitude))
        }
    }
}
