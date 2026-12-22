package com.longrange.dragcurve.web.screens.calc

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.longrange.dragcurve.engine.Engine
import com.longrange.dragcurve.engine.clicks
import com.longrange.dragcurve.model.AppInfo
import com.longrange.dragcurve.model.AppSettings
import com.longrange.dragcurve.model.ShotInputs
import com.longrange.dragcurve.model.SpinDriftModel
import com.longrange.dragcurve.ui.calc.Adjust
import com.longrange.dragcurve.ui.calc.BcSelection
import com.longrange.dragcurve.ui.calc.CalcGuard
import com.longrange.dragcurve.ui.calc.DensityAltitude
import com.longrange.dragcurve.ui.calc.LoadFlags
import com.longrange.dragcurve.ui.calc.AmmoTempText
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.Units
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.BigButton
import com.longrange.dragcurve.web.ChoiceRow
import com.longrange.dragcurve.web.CustomRow
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Foldable
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.Icons
import com.longrange.dragcurve.web.NavRow
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.NumberRow
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.ScreenFrame
import com.longrange.dragcurve.web.ScreenId
import com.longrange.dragcurve.web.StepperRow
import com.longrange.dragcurve.web.SwitchRow
import com.longrange.dragcurve.web.ToolbarIcon
import com.longrange.dragcurve.web.nowMs
import com.longrange.dragcurve.web.sky
import kotlinx.coroutines.delay
import kotlin.math.abs

private var resetHandled = false
private var noticesDone = false

private sealed class Answer {
    abstract val button: String
    class Hint(val message: String, override val button: String) : Answer()
    class Result(
        val elev: String, val elevUnit: String, val elevSub: String, val elevSay: String,
        val windCaption: String, val wind: String, val windUnit: String, val windSub: String, val windSay: String,
        val extra: String?,
    ) : Answer() { override val button get() = OPEN_SOLUTION }
}

private const val OPEN_SOLUTION = "Full solution & table"

private fun solveAnswer(sel: Selected, s: ShotInputs, st: AppSettings): Answer {
    val r = sel.rifle ?: return Answer.Hint("Welcome. Start by adding your firearm.", "Add a firearm")
    val l = sel.load ?: return Answer.Hint("Next, add the ammo you shoot in ${r.name}.", "Add ammo")
    val b = sel.bullet ?: return Answer.Hint("This ammo's bullet isn't available. Import the bullet library or edit the ammo.", OPEN_SOLUTION)
    CalcGuard.problem(r, l, b)?.let { return Answer.Hint(it, OPEN_SOLUTION) }
    val sol = runCatching { Engine.solve(r, l, b, s, maxRangeYd = s.distanceYd, stepYd = s.distanceYd.coerceAtLeast(1.0)) }
        .getOrElse { e -> return Answer.Hint("Can't work out this shot: ${e.message ?: "check the inputs"}", OPEN_SOLUTION) }
    val row = sol.at(s.distanceYd)
    val pm = st.usePlusMinus; val prec = st.outputPrecision
    val elev = Adjust.text(Adjust.dial(row.comeUpMil, r.elevationUnit, r.elevationCorrection), Adjust.Axis.ELEVATION, prec, r.elevationClick, pm)
    val elevClicks = Adjust.clicksText(clicks(row.comeUpMil, r.elevationUnit, r.elevationClick, r.elevationCorrection), Adjust.Axis.ELEVATION, pm)
    val wind = Adjust.text(Adjust.dial(row.windageMil, r.windageUnit, r.windageCorrection), Adjust.Axis.WINDAGE, prec, r.windageClick, pm)
    val windClicks = Adjust.clicksText(clicks(row.windageMil, r.windageUnit, r.windageClick, r.windageCorrection), Adjust.Axis.WINDAGE, pm)
    val eu = Adjust.unitLabel(r.elevationUnit); val wu = Adjust.unitLabel(r.windageUnit)
    val extra = when {
        s.targetSpeedMph != 0.0 && s.windSpeed2Mph > 0 -> "Lead and the second wind are on the full solution."
        s.targetSpeedMph != 0.0 -> "The lead for the moving target is on the full solution."
        s.windSpeed2Mph > 0 -> "The second wind is on the full solution."
        else -> null
    }
    return Answer.Result(
        elev, eu, WindWords.direction(elev) + "$elevClicks clicks", "Elevation ${WindWords.direction(elev)}$elev $eu, $elevClicks clicks",
        if (s.windSpeed2Mph > 0) "WINDAGE (WIND 1)" else "WINDAGE", wind, wu, WindWords.direction(wind) + "$windClicks clicks",
        "Windage ${WindWords.direction(wind)}$wind $wu, $windClicks clicks", extra,
    )
}

private fun gravityText(sh: ShotInputs, st: AppSettings): String {
    val g = Engine.gravityFor(sh)
    if (!sh.localGravity) return "Off: uses standard gravity, ${Num.fixed(g, 3)} m/s²"
    return "${Num.fixed(g, 3)} m/s² at ${Num.fixed(sh.latitudeDeg, 1)}°, " +
        Num.trim(Units.toDisplay(Quantity.ALTITUDE, sh.atmosphere.altitudeFt, st), 0) + " " + Units.label(Quantity.ALTITUDE, st)
}

private fun angleSummary(sh: ShotInputs): String {
    val parts = ArrayList<String>()
    parts += when {
        sh.lookAngleDeg > 0 -> "Uphill ${Num.trim(sh.lookAngleDeg, 1)}°"
        sh.lookAngleDeg < 0 -> "Downhill ${Num.trim(-sh.lookAngleDeg, 1)}°"
        else -> "Level shot"
    }
    if (sh.cantDeg != 0.0) parts += "cant ${Num.trim(sh.cantDeg, 1)}°"
    parts += if (sh.targetSpeedMph == 0.0) "target not moving"
    else "target moving ${if (sh.targetSpeedMph > 0) "right" else "left"} at ${speedText(abs(sh.targetSpeedMph))}"
    return parts.joinToString(" · ")
}

private fun weatherSummary(sh: ShotInputs, st: AppSettings, l: com.longrange.dragcurve.model.Load?): String {
    val a = sh.atmosphere
    val temp = Num.trim(Units.toDisplay(Quantity.TEMPERATURE, a.temperatureF, st), 0) + " " + Units.label(Quantity.TEMPERATURE, st)
    val da = Num.trim(Units.toDisplay(Quantity.ALTITUDE, DensityAltitude.of(a), st), 0) + " " + Units.label(Quantity.ALTITUDE, st)
    val air = if (st.useDensityAltitude) "$temp · density altitude $da"
    else temp + " · " + Num.trim(Units.toDisplay(Quantity.PRESSURE, a.pressureInHg, st), 2) + " " + Units.label(Quantity.PRESSURE, st) +
        " · " + Num.trim(a.humidityPct, 0) + "% humidity"
    val ammo = sh.ammoTempF?.let { " · ammo " + AmmoTempText.temp(it, st) } ?: ""
    val mv = if (l != null && AmmoTempText.dependsOnTemperature(l))
        " · " + Num.trim(Units.toDisplay(Quantity.VELOCITY, Engine.muzzleVelocity(l, sh.ammoTemperatureF), st), 0) + " " + Units.label(Quantity.VELOCITY, st)
    else ""
    return air + ammo + mv
}

private fun fineSummary(sh: ShotInputs): String {
    fun onOff(b: Boolean) = if (b) "on" else "off"
    return "Spin drift ${onOff(sh.spinDrift)} · aerodynamic jump ${onOff(sh.aeroJump)} · Coriolis ${onOff(sh.coriolis)}" +
        if (sh.localGravity) " · local gravity on" else ""
}

@Composable
fun CalculatorScreen(route: Route) {
    val store = AppState.store
    val st = AppState.settings
    val rev = AppState.rev
    val onTop = AppState.stack.lastOrNull() === route
    remember {
        if (!resetHandled) {
            resetHandled = true
            if (!st.saveLastInputs) store.saveLastShot(ShotInputs())
        }
        0
    }
    var shot by remember { mutableStateOf(store.lastShot()) }
    LaunchedEffect(onTop) { if (onTop) shot = store.lastShot() }
    val sel = remember(rev, onTop) { Selected.resolve(store).also { RecentGear.used(it.rifle?.id, it.load?.id) } }
    var moveRight by remember { mutableStateOf(shot.targetSpeedMph.let { if (it != 0.0) it > 0 else CalcPrefs.bool("moveRight", true) }) }
    val focus = LocalFocusManager.current

    LaunchedEffect(onTop) { if (onTop) Notices.start() }

    fun update(f: ShotInputs.() -> ShotInputs) {
        shot = shot.f()
        store.saveLastShot(shot)
    }

    fun pickRifle() = QuickPicker.firearm()
    fun pickAmmo() { val r = sel.rifle ?: return pickRifle(); QuickPicker.ammo(r.id) }

    val answer: Answer = remember(sel, shot, st, rev) { solveAnswer(sel, shot, st) }

    fun calculate() {
        focus.clearFocus()
        if (!sel.complete) {
            when {
                sel.rifle == null -> pickRifle()
                sel.load == null -> pickAmmo()
                else -> AppState.snack("This ammo's bullet isn't available — import the bullet library or edit the ammo.", "Libraries") {
                    AppState.open(ScreenId.LIBRARIES)
                }
            }
            return
        }
        CalcGuard.problem(sel.rifle!!, sel.load!!, sel.bullet!!)?.let { AppState.toast(it, long = true); return }
        store.saveLastShot(shot)
        AppState.open(ScreenId.SOLUTION)
    }

    ScreenFrame(
        ScreenId.CALCULATOR.title, route, showLogo = true,
        actions = { ToolbarIcon(Icons.settings, "Settings") { AppState.open(ScreenId.SETTINGS) } },
        bottom = { AnswerPanel(answer) { calculate() } },
    ) {
        val sh = shot

        Header("Firearm and ammo")
        Group {
            NavRow("Firearm", sel.rifle?.name ?: "Tap to add a firearm", first = true) { pickRifle() }
            val loadSub = sel.load?.let { l -> listOfNotNull(LoadFlags.text(l, sel.bullet), BcSelection.summary(l, sel.bullet)).joinToString(" · ") }
            NavRow("Ammo", sel.load?.name ?: if (sel.rifle == null) "Add a firearm first" else "Tap to add ammo", sub = loadSub) { pickAmmo() }
        }

        Header("Distance to target")
        Group {
            StepperRow("Distance", Quantity.DISTANCE, sh.distanceYd, first = true,
                onChange = { v -> if (v != null && v > 0 && v <= 5000) update { copy(distanceYd = v) } },
                onStep = { dir ->
                    val stepDisp = Units.toDisplay(Quantity.DISTANCE, st.solutionStepYd.coerceAtLeast(0.1), st)
                    val cur = Units.toDisplay(Quantity.DISTANCE, shot.distanceYd, st)
                    val yd = Units.fromDisplay(Quantity.DISTANCE, (rint(cur / stepDisp) + dir) * stepDisp, st)
                    if (yd > 0 && yd <= 5000) update { copy(distanceYd = yd) }
                })
        }

        Header("Wind")
        Group {
            StepperRow("Wind speed", Quantity.SPEED, sh.windSpeed1Mph, first = true,
                onChange = { v -> if (v != null && v >= 0 && v < 100) update { copy(windSpeed1Mph = v) } },
                onStep = { dir ->
                    val next = (rint(Units.toDisplay(Quantity.SPEED, shot.windSpeed1Mph, st)) + dir).coerceIn(0.0, 99.0)
                    update { copy(windSpeed1Mph = Units.fromDisplay(Quantity.SPEED, next, st)) }
                })
            CustomRow {
                WindDirectionBlock(sh.windAngleDeg,
                    onPick = { deg -> focus.clearFocus(); shot = shot.copy(windAngleDeg = deg) },
                    onRelease = { store.saveLastShot(shot) })
            }
            NumberRow("Exact angle", Quantity.ANGLE, sh.windAngleDeg, { v ->
                if (v != null && v >= 0 && v <= 360) update { copy(windAngleDeg = v) }
            }, decimals = 0, sub = "The dial snaps to the half hour. Type any angle here")
            NumberRow("Second wind speed", Quantity.SPEED, sh.windSpeed2Mph, { v -> if (v != null && v >= 0 && v < 100) update { copy(windSpeed2Mph = v) } },
                sub = "Optional. For gusts: shows a second windage. 0 = not used")
        }

        Header("More conditions")
        Note("Set these once for the day. Tap a card to open it.")

        Fold("angle", "Slope and moving target", angleSummary(sh)) {
            NumberRow("Uphill / downhill angle", Quantity.ANGLE, sh.lookAngleDeg, { v -> if (v != null && abs(v) < 90) update { copy(lookAngleDeg = v) } },
                signed = true, sub = "Also called look angle. + uphill, − downhill",
                action = "Measure with phone" to { ShotTools.tilt { deg -> update { copy(lookAngleDeg = deg) } } })
            NumberRow("Cant", Quantity.ANGLE, sh.cantDeg, { v -> if (v != null && abs(v) <= 90) update { copy(cantDeg = v) } },
                signed = true, sub = "Firearm leaning sideways. + is clockwise")
            NumberRow("Target speed", Quantity.SPEED, abs(sh.targetSpeedMph), { v ->
                if (v != null && v >= 0) update { copy(targetSpeedMph = if (moveRight) v else -v) }
            }, sub = "0 when the target is not moving")
            SegmentedRow("Target moves", listOf("← Left", "Right →"), if (moveRight) 1 else 0) { i ->
                moveRight = i == 1
                CalcPrefs.putBool("moveRight", moveRight)
                update { copy(targetSpeedMph = abs(targetSpeedMph) * if (moveRight) 1 else -1) }
            }
        }

        Fold("weather", "Weather", weatherSummary(sh, st, sel.load)) {
            if (st.useDensityAltitude) {
                NumberRow("Density altitude", Quantity.ALTITUDE, DensityAltitude.of(sh.atmosphere), { v ->
                    if (v != null && v > -5000 && v < 30000) update { copy(atmosphere = DensityAltitude.atmosphere(v, atmosphere.temperatureF)) }
                }, signed = true, sub = "One number for how thin the air is")
                NumberRow("Temperature", Quantity.TEMPERATURE, sh.atmosphere.temperatureF, { v ->
                    if (v != null && v > -80 && v < 160) update { copy(atmosphere = DensityAltitude.atmosphere(DensityAltitude.of(atmosphere), v)) }
                }, signed = true)
            } else {
                NumberRow("Temperature", Quantity.TEMPERATURE, sh.atmosphere.temperatureF, { v ->
                    if (v != null && v > -80 && v < 160) update { copy(atmosphere = atmosphere.copy(temperatureF = v)) }
                }, signed = true)
                NumberRow("Pressure", Quantity.PRESSURE, sh.atmosphere.pressureInHg, { v ->
                    if (v != null && v > 10 && v < 35) update { copy(atmosphere = atmosphere.copy(pressureInHg = v)) }
                })
                SwitchRow("Pressure was measured here", sh.atmosphere.pressureIsAbsolute, { c ->
                    update { copy(atmosphere = atmosphere.copy(pressureIsAbsolute = c)) }
                }, sub = "On: station (absolute) pressure from a weather meter at your position. Off: sea-level pressure from a forecast")
                NumberRow("Altitude", Quantity.ALTITUDE, sh.atmosphere.altitudeFt, { v ->
                    if (v != null && v > -2000 && v < 30000) update { copy(atmosphere = atmosphere.copy(altitudeFt = v)) }
                }, signed = true, sub = "Height above sea level")
                NumberRow("Humidity", Quantity.HUMIDITY, sh.atmosphere.humidityPct, { v ->
                    if (v != null && v >= 0 && v <= 100) update { copy(atmosphere = atmosphere.copy(humidityPct = v)) }
                })
                ValueRow("Density altitude", Num.trim(Units.toDisplay(Quantity.ALTITUDE, DensityAltitude.of(sh.atmosphere), st), 0) + " " +
                    Units.label(Quantity.ALTITUDE, st), sub = "Worked out from the values above")
            }
            NumberRow("Ammo temperature", Quantity.TEMPERATURE, sh.ammoTempF, { v ->
                if (v == null) update { copy(ammoTempF = null) }
                else if (v > -80 && v < 160) update { copy(ammoTempF = v) }
            }, signed = true, hint = "air", sub = "Optional, if it differs from the air. Blank = air")
            sel.load?.let { l ->
                ValueRow("Muzzle velocity", AmmoTempText.speed(l, sh, st).replace(" (ammo)", "").replace(" (air)", ""), sub = AmmoTempText.source(l))
            }
        }

        Fold("fine", "Fine corrections", fineSummary(sh)) {
            SwitchRow("Spin drift", sh.spinDrift, { c -> update { copy(spinDrift = c) } }, sub = "Sideways drift caused by the bullet's spin")
            val models = listOf(SpinDriftModel.MEASURED, SpinDriftModel.LITZ)
            ChoiceRow("Spin drift method", listOf("Measured (default)", "Classic Litz"), models.indexOf(sh.spinDriftModel).coerceAtLeast(0), { i ->
                update { copy(spinDriftModel = models[i]) }
            })
            StabilityRow(sel, sh)
            SwitchRow("Aerodynamic jump", sh.aeroJump, { c -> update { copy(aeroJump = c) } }, sub = "Small up / down shift caused by a crosswind")
            SwitchRow("Coriolis", sh.coriolis, { c -> update { copy(coriolis = c) } }, sub = "The Earth's rotation. Matters on very long shots")
            SwitchRow("Local gravity", sh.localGravity, { c -> update { copy(localGravity = c) } }, sub = gravityText(sh, st))
            if (sh.coriolis || sh.localGravity) {
                NumberRow("Latitude", Quantity.ANGLE, sh.latitudeDeg, { v -> if (v != null && abs(v) <= 90) update { copy(latitudeDeg = v) } },
                    signed = true, sub = "+ north, − south. Used by Coriolis and local gravity",
                    action = "Use my location" to { ShotTools.latitude { lat -> update { copy(latitudeDeg = lat) } } })
            }
            if (sh.coriolis) {
                NumberRow("Direction of fire", Quantity.ANGLE, sh.azimuthDeg, { v -> if (v != null && v >= 0 && v <= 360) update { copy(azimuthDeg = v) } },
                    decimals = 0, sub = "Compass bearing (azimuth). 0 = north, 90 = east",
                    action = "Measure with compass" to { ShotTools.compass { az -> update { copy(azimuthDeg = az) } } })
            }
        }
        EndSpace()
    }
}

@Composable
private fun Fold(key: String, title: String, summary: String, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(CalcPrefs.bool("open_$key", false)) }
    val focus = LocalFocusManager.current
    Foldable(title, summary, open, { o -> open = o; CalcPrefs.putBool("open_$key", o); focus.clearFocus() }, content)
}

@Composable
private fun StabilityRow(sel: Selected, sh: ShotInputs) {
    val r = sel.rifle; val l = sel.load; val b = sel.bullet
    val sg = if (r == null || l == null || b == null) null
        else runCatching { Engine.stability(b, r, Engine.muzzleVelocity(l, sh.ammoTemperatureF), sh.atmosphere) }.getOrNull()?.takeIf { !it.isNaN() }
    val note = when { sg == null -> ""; sg < 1.0 -> "  not stable"; sg < 1.4 -> "  borderline"; else -> "" }
    ValueRow("Bullet stability (Sg)", sg?.let { Num.fixed(it, 2) + note } ?: "—", color = if (note.isNotEmpty()) sky.warn else null,
        sub = "1.4 or more is stable")
}

@Composable
private fun AnswerPanel(answer: Answer?, onButton: () -> Unit) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        when (answer) {
            is Answer.Result -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    ResultCell("ELEVATION", answer.elev, answer.elevUnit, answer.elevSub, answer.elevSay, sky.elevation, Modifier.weight(1f))
                    ResultCell(answer.windCaption, answer.wind, answer.windUnit, answer.windSub, answer.windSay, sky.windage, Modifier.weight(1f))
                }
                answer.extra?.let {
                    Text(it, fontSize = 15.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
                }
            }
            is Answer.Hint -> Text(answer.message, fontSize = 18.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
            null -> {}
        }
        BigButton(answer?.button ?: OPEN_SOLUTION, onClick = onButton)
    }
}

@Composable
private fun ResultCell(caption: String, value: String, unit: String, sub: String, say: String, color: Color, modifier: Modifier) {
    Column(modifier.padding(horizontal = 4.dp).clearAndSetSemantics { contentDescription = say }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(caption, fontSize = 14.sp, letterSpacing = 0.08.em, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom) {
            SettlingNumber(value, color, 36)
            Text(unit, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
        }
        Text(sub, fontSize = 16.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
    }
}

private object Notices {
    fun start() {
        if (noticesDone) return
        noticesDone = true
        when {
            !CalcPrefs.bool("disclaimerSeen", false) -> disclaimer {
                CalcPrefs.putBool("disclaimerSeen", true)
                noticesDone = false
                start()
            }
            !CalcPrefs.bool("guideShown", false) -> {
                CalcPrefs.putBool("guideShown", true)
                if (AppState.store.rifles().isEmpty()) AppState.open(ScreenId.GUIDE)
            }
            else -> backupReminder()
        }
    }

    private fun disclaimer(onOk: () -> Unit) {
        lateinit var d: Dialog
        d = Dialog.Custom {
            AlertDialog(
                onDismissRequest = {},
                properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
                title = { Text(AppInfo.DISCLAIMER_TITLE) },
                text = { Text(AppInfo.DISCLAIMER, style = MaterialTheme.typography.bodyLarge) },
                confirmButton = { TextButton(onClick = { AppState.dismiss(d); onOk() }) { Text("I understand") } },
            )
        }
        AppState.show(d)
    }

    private fun backupReminder() {
        val now = nowMs()
        val first = CalcPrefs.long("reminderFirstSeen")
        if (first == 0L) { CalcPrefs.putLong("reminderFirstSeen", now); return }
        val due = BackupReminder.due(now, first, CalcPrefs.long("reminderShownAt"), hasGear = AppState.store.rifles().isNotEmpty() && !com.longrange.dragcurve.web.DriveSync.enabled)
        if (!due) return
        CalcPrefs.putLong("reminderShownAt", now)
        AppState.show(Dialog.Confirm(
            "Back up your gear?",
            "Your firearms and ammo are kept in this browser only. For a copy you can always reach, save a backup file now, " +
                "or keep your devices in step with sync in Backup & sync.",
            yes = "Export now", no = "Not now", neutral = "Backup & sync",
            onNeutral = { AppState.open(ScreenId.BACKUP_SYNC) },
            onYes = { AppState.open(ScreenId.BACKUP_SYNC, "action" to "export") },
        ))
    }
}
