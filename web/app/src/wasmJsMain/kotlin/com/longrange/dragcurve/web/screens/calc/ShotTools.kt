package com.longrange.dragcurve.web.screens.calc

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.WindText
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.Fix
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.sin

internal object ShotTools {
    var lastFix: Fix? = null

    private const val NO_SENSOR = "This phone has no suitable sensor."
    private const val NO_ACCESS = "Motion and orientation access isn't available for this page. " +
        "Allow it when the browser asks (on iPhone: tap \"Allow\" after tapping the button), or type the value in."

    fun tilt(onUse: (Double) -> Unit) {
        val title = "Uphill / downhill angle"
        withMotion(title) {
            show(title, "Lay the phone on the firearm (scope or rail) with its top edge pointing at the target. + = uphill.",
                compass = false, onUse = onUse)
        }
    }

    fun compass(onUse: (Double) -> Unit) {
        val title = "Direction of fire"
        withMotion(title) {
            show(title, "Hold the phone flat with its top edge pointing at the target; keep away from steel. " +
                "Magnetic — a web page can't work out the declination at your location, so add it yourself for true north.",
                compass = true, onUse = onUse)
        }
    }

    fun latitude(onLatitude: (Double) -> Unit) {
        AppState.toast("Getting location…", long = true)
        Browser.locate { fix, reason ->
            if (AppState.snack?.text == "Getting location…") AppState.snack = null
            if (fix == null) AppState.toast(reason.ifEmpty { "No location available. Turn on Location and try again, or type the latitude." }, long = true)
            else { lastFix = fix; onLatitude(rint(fix.lat * 10) / 10) }
        }
    }

    private fun withMotion(title: String, then: () -> Unit) {
        Browser.orientationPermission { ok -> if (ok) then() else AppState.alert(title, NO_ACCESS) }
    }

    private fun show(title: String, note: String, compass: Boolean, onUse: (Double) -> Unit) {
        lateinit var d: Dialog
        d = Dialog.Custom { SensorDialog(title, note, compass, onClose = { AppState.dismiss(d) }, onUse = onUse) }
        AppState.show(d)
    }

    @Composable
    private fun SensorDialog(title: String, note: String, compass: Boolean, onClose: () -> Unit, onUse: (Double) -> Unit) {
        var value by remember { mutableStateOf<Double?>(null) }
        var smooth by remember { mutableStateOf<Double?>(null) }
        var noSensor by remember { mutableStateOf(false) }
        DisposableEffect(Unit) {
            Browser.startOrientation { heading, beta, _, _ ->
                if (compass) {
                    if (heading != null && !heading.isNaN()) value = WindText.normalize(rint(heading))
                } else if (!beta.isNaN()) {
                    val deg = asin(sin(beta * PI / 180.0).coerceIn(-1.0, 1.0)) * 180.0 / PI
                    val s = smooth?.let { it + 0.2 * (deg - it) } ?: deg
                    smooth = s
                    value = rint(s * 10) / 10
                }
            }
            onDispose { Browser.stopOrientation() }
        }
        LaunchedEffect(Unit) {
            delay(3000)
            if (value == null) noSensor = true
        }
        val v = value
        val text = when {
            v == null -> "—"
            compass -> NorthText.describe(v)
            else -> Num.fixed(v, 1) + "°"
        }
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text(title) },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(text, fontSize = if (compass && v != null) 32.sp else 40.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })
                    if (noSensor && v == null) Text(NO_SENSOR, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    Text(note, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { onClose(); value?.let(onUse) }, enabled = v != null) { Text("Use this value") } },
            dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
        )
    }
}
