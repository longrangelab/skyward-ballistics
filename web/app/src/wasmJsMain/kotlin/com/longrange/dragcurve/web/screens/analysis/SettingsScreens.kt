package com.longrange.dragcurve.web.screens.analysis

import androidx.compose.runtime.Composable
import com.longrange.dragcurve.model.AppInfo
import com.longrange.dragcurve.model.AppSettings
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.Units
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.InfoRow
import com.longrange.dragcurve.web.NavRow
import com.longrange.dragcurve.web.NumberRow
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.ScreenFrame

const val WEB_VERSION = "1.6 (web)"

fun showDisclaimer(onOk: (() -> Unit)? = null) {
    if (onOk == null) AppState.alert(AppInfo.DISCLAIMER_TITLE, AppInfo.DISCLAIMER)
    else AppState.show(Dialog.Alert(AppInfo.DISCLAIMER_TITLE, AppInfo.DISCLAIMER, ok = "I understand", onOk = onOk))
}

fun openLink(url: String) {
    runCatching { Browser.openLink(url) }.onFailure { AppState.toast("Couldn't open the link. The address is $url", long = true) }
}

internal fun withDistanceUnit(s: AppSettings, unit: String): AppSettings {
    if (s.distanceUnit == unit) return s
    val n = s.copy(distanceUnit = unit)
    fun keep(yd: Double): Double = Units.fromDisplay(Quantity.DISTANCE, kotlin.math.round(Units.toDisplay(Quantity.DISTANCE, yd, s)), n)
    return n.copy(solutionStepYd = keep(s.solutionStepYd), tableStepYd = keep(s.tableStepYd), tableMaxYd = keep(s.tableMaxYd))
}

@Composable
fun SettingsScreen(route: Route) = ScreenFrame(route.id.title, route) {
    val s = AppState.settings
    fun save(n: AppSettings) = AppState.saveSettings(n)
    val cur: () -> AppSettings = { AppState.settings }

    Header("Display")
    Group {
        PickRow("Text size", UiPrefs.TEXT_LABELS, UiPrefs.textScaleIndex, first = true,
            sub = "Makes all text in the app bigger, on top of your phone's own font size") { i -> UiPrefs.setTextScaleIndex(i) }
        PickRow("Motion", listOf("Full", "Reduced"), if (UiPrefs.reducedMotionChoice) 1 else 0,
            sub = "Reduced: changes happen at once. The phone's own \"Reduce Motion\" setting does the same") { i -> UiPrefs.setReducedMotion(i == 1) }
        val themes = listOf("system", "light", "dark")
        PickRow("Colours", listOf("Same as phone", "Light (daylight)", "Dark (low light)"), themes.indexOf(s.theme).coerceAtLeast(0)) { i ->
            save(cur().copy(theme = themes[i]))
        }
        InfoRow("Keep screen on", "Android app",
            sub = "A web page can't reliably keep the screen awake. On iPhone, set a longer Auto-Lock in Settings → Display & Brightness while you shoot")
    }

    Header("Units")
    Group {
        PickRow("Distance", listOf("Yards", "Meters"), if (s.distanceUnit == "m") 1 else 0, first = true) { i ->
            save(withDistanceUnit(cur(), if (i == 1) "m" else "yd"))
        }
        PickRow("Weather", listOf("Imperial (ft, inHg, °F)", "Metric (m, hPa, °C)"), if (s.atmosphereUnits == "metric") 1 else 0) { i ->
            save(cur().copy(atmosphereUnits = if (i == 1) "metric" else "imperial"))
        }
        PickRow("Everything else", listOf("Imperial (in, fps, ft-lb, mph)", "Metric (cm, m/s, J, m/s)"), if (s.otherUnits == "metric") 1 else 0,
            sub = "Bullet path, speed, energy and wind") { i ->
            save(cur().copy(otherUnits = if (i == 1) "metric" else "imperial"))
        }
    }

    Header("Entering a shot")
    Group {
        ToggleRow("Remember my last shot", s.saveLastInputs, first = true, sub = "Brings back the distance, wind and weather you used last time") { c ->
            save(cur().copy(saveLastInputs = c))
        }
        ToggleRow("Enter density altitude", s.useDensityAltitude,
            sub = "Type one density-altitude number and the temperature, instead of altitude, pressure and humidity") { c ->
            save(cur().copy(useDensityAltitude = c))
        }
        NumberRow("Distance step", Quantity.DISTANCE, s.solutionStepYd, { v -> if (v != null && v > 0) save(cur().copy(solutionStepYd = v)) },
            decimals = 1, sub = "How far each tap of − or + moves the distance")
    }

    Header("Showing the answer")
    Group {
        ToggleRow("Show + and − instead of letters", s.usePlusMinus, first = true,
            sub = "Off: U / D for up and down, R / L for right and left. On: + and −") { c -> save(cur().copy(usePlusMinus = c)) }
        val precs = listOf("tenth", "hundredth", "click")
        PickRow("Round the answer to", listOf("One decimal (0.1)", "Two decimals (0.01)", "The nearest click"), precs.indexOf(s.outputPrecision).coerceAtLeast(0)) { i ->
            save(cur().copy(outputPrecision = precs[i]))
        }
    }

    Header("Trajectory table")
    Group {
        NumberRow("Row spacing", Quantity.DISTANCE, s.tableStepYd, { v -> if (v != null && v >= 1) save(cur().copy(tableStepYd = v)) }, first = true,
            decimals = 1, sub = "Distance between rows of the table")
        NumberRow("Furthest distance", Quantity.DISTANCE, s.tableMaxYd, { v -> if (v != null && v >= 50 && v <= 5000) save(cur().copy(tableMaxYd = v)) },
            sub = "Where the table stops")
        ToggleRow("Furthest distance first", s.tableSortDescending, sub = "Lists the table from far to near") { c -> save(cur().copy(tableSortDescending = c)) }
    }

    Header("About")
    Group {
        InfoRow("Version", "Skyward Ballistics $WEB_VERSION", first = true)
        NavRow(AppInfo.DISCLAIMER_TITLE, sub = "Predictions, not guarantees: confirm with live fire") { showDisclaimer() }
        NavRow("Privacy policy", sub = "Your data stays in this browser on this device unless you choose to export or share it") { openLink(AppInfo.PRIVACY_URL) }
        NavRow("License", "GPL-3.0", sub = AppInfo.LICENSE_NOTE) { openLink(AppInfo.LICENSE_URL) }
        NavRow("Source code", sub = "On GitHub") { openLink(AppInfo.SOURCE_URL) }
    }
    EndSpace()
}
