package com.longrange.dragcurve.web.screens.calc

import com.longrange.dragcurve.ui.calc.AmmoTempText
import com.longrange.dragcurve.engine.TempSpeeds
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.engine.Engine
import com.longrange.dragcurve.engine.Truing
import com.longrange.dragcurve.exchange.EmpiricalLink
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.model.ShotInputs
import com.longrange.dragcurve.ui.calc.Adjust
import com.longrange.dragcurve.ui.calc.Calibration
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.Units
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.BigButton
import com.longrange.dragcurve.web.CustomRow
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.InfoRow
import com.longrange.dragcurve.web.Note
import kotlin.math.abs

internal object ImpactCheck {
    const val MIN_MIL = -5.0
    const val MAX_MIL = 200.0

    fun maxRangeYd(tableMaxYd: Double) = maxOf(tableMaxYd, 3000.0)
    fun distanceOk(yd: Double?, maxYd: Double) = yd != null && yd > 0 && yd <= maxYd
    fun actualOk(mil: Double?) = mil != null && mil >= MIN_MIL && mil <= MAX_MIL
}

internal class CalibrateState {
    var velocityMode by mutableStateOf(true)
    val distText = mutableStateListOf(*Array(ROWS) { "" })
    val actualText = mutableStateListOf(*Array(ROWS) { "" })
    var result by mutableStateOf<Truing.Result?>(null)
    var resultForVelocity = true
    var skipped: List<String> = emptyList()

    fun dist(i: Int): Double? = Num.parse(distText[i])?.let { Units.fromDisplay(Quantity.DISTANCE, it, AppState.settings) }
    fun actual(i: Int): Double? = Num.parse(actualText[i])

    companion object { const val ROWS = 5 }
}

@Composable
internal fun CalibratePanel(cal: CalibrateState, r: Rifle, l: Load, b: Bullet, shot: ShotInputs) {
    val st = AppState.settings
    val eu = Adjust.unitLabel(r.elevationUnit)
    val maxYd = ImpactCheck.maxRangeYd(st.tableMaxYd)

    fun distError(i: Int): String? {
        val d = cal.dist(i) ?: return null
        if (ImpactCheck.distanceOk(d, maxYd)) return null
        return if (d <= 0) "Above 0" else "Max " + Num.trim(Units.toDisplay(Quantity.DISTANCE, maxYd, st), 0) + " " + Units.label(Quantity.DISTANCE, st)
    }
    fun actualMil(i: Int): Double? = cal.actual(i)?.let { Calibration.dialToMil(it, r.elevationUnit, r.elevationCorrection) }
    fun actualError(i: Int): String? {
        val mil = actualMil(i) ?: return null
        if (ImpactCheck.actualOk(mil)) return null
        val lo = Adjust.dial(ImpactCheck.MIN_MIL, r.elevationUnit, r.elevationCorrection)
        val hi = Adjust.dial(ImpactCheck.MAX_MIL, r.elevationUnit, r.elevationCorrection)
        return "${Num.trim(lo, 0)} to ${Num.trim(hi, 0)} ${Adjust.unitLabel(r.elevationUnit)}"
    }
    fun impacts(): List<Truing.Impact> = (0 until CalibrateState.ROWS).mapNotNull { i ->
        val d = cal.dist(i); val m = actualMil(i)
        if (d != null && ImpactCheck.distanceOk(d, maxYd) && m != null && ImpactCheck.actualOk(m)) Truing.Impact(d, m) else null
    }
    fun problems(): List<String> = (0 until CalibrateState.ROWS).mapNotNull { i ->
        val hasD = cal.dist(i) != null; val hasA = cal.actual(i) != null
        val why = when {
            !hasD && !hasA -> null
            !hasD -> "no distance"
            !hasA -> "no actual elevation"
            distError(i) != null -> "distance out of range (${distError(i)})"
            actualError(i) != null -> "elevation out of range (${actualError(i)})"
            else -> null
        }
        why?.let { "Row ${i + 1}: $it" }
    }

    val ranges = (0 until CalibrateState.ROWS).map { i -> cal.dist(i)?.takeIf { ImpactCheck.distanceOk(it, maxYd) } }
    val predicted: Pair<List<String>, String> = remember(ranges, r, l, b, shot, st, cal.velocityMode) {
        val valid = ranges.filterNotNull()
        if (valid.isEmpty()) return@remember List(CalibrateState.ROWS) { "—" } to ""
        val res = runCatching {
            val max = valid.max()
            Engine.solve(r, l, b, shot.copy(distanceYd = max), maxRangeYd = max, stepYd = max, extraRangesYd = valid)
        }.getOrNull() ?: return@remember List(CalibrateState.ROWS) { "—" } to ""
        val machs = mutableListOf<Double>()
        val texts = ranges.map { d ->
            val row = d?.let { x -> res.rows.minByOrNull { abs(it.rangeYd - x) } }
            if (row != null) machs += row.mach
            row?.let {
                Adjust.text(Adjust.dial(it.comeUpMil, r.elevationUnit, r.elevationCorrection), Adjust.Axis.ELEVATION, "hundredth", r.elevationClick, st.usePlusMinus)
            } ?: "—"
        }
        texts to (Calibration.hint(cal.velocityMode, machs) ?: "")
    }

    Header("Current conditions")
    Group {
        InfoRow("Uphill / downhill angle", Num.trim(shot.lookAngleDeg, 1) + "°", first = true)
        InfoRow("Temperature", Num.trim(Units.toDisplay(Quantity.TEMPERATURE, shot.atmosphere.temperatureF, st), 1) + " " + Units.label(Quantity.TEMPERATURE, st))
        if (shot.ammoTempF != null) InfoRow("Ammo temperature", AmmoTempText.temp(shot.ammoTemperatureF, st))
        InfoRow("Wind", speedText(shot.windSpeed1Mph) + " @ " + Num.trim(shot.windAngleDeg, 0) + "°")
        InfoRow("Muzzle Velocity", velText(Engine.muzzleVelocity(l, shot.ammoTemperatureF)),
            sub = if (AmmoTempText.dependsOnTemperature(l)) "at this temperature" else null)
        InfoRow("Drag Scale Factor", Num.trim(l.dragScaleFactor, 4))
    }

    Header("Match the app to your real hits")
    Group {
        SegmentedRow("Adjust", listOf("Velocity", "Drag"), if (cal.velocityMode) 0 else 1, first = true) { i ->
            cal.velocityMode = i == 0; cal.result = null
        }
    }
    Note("Shoot at known distances, then type the distance and the elevation you really had to dial to hit. " +
        "Adjust Velocity for most shots (bullet still well above the speed of sound); adjust Drag for very long shots near or past it. " +
        "Use the same unit as your scope ($eu).")
    if (predicted.second.isNotEmpty()) Note(predicted.second)

    Header("Your hits")
    Group {
        CustomRow(first = true) {
            Row(Modifier.fillMaxWidth()) {
                listOf("Distance (${Units.label(Quantity.DISTANCE, st)})" to 1f, "Dialed ($eu)" to 1.3f, "App says" to 0.9f).forEach { (t, w) ->
                    Text(t, Modifier.weight(w), fontSize = 15.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        for (i in 0 until CalibrateState.ROWS) {
            CustomRow(padding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                ImpactRow(cal, i, predicted.first[i], distError(i), actualError(i), last = i == CalibrateState.ROWS - 1)
            }
        }
    }
    BigButton("Calibrate", Modifier.padding(top = 10.dp)) {
        val imp = impacts()
        val probs = problems()
        if (imp.isEmpty()) {
            AppState.alert("Calibrate", "Enter at least one distance with the elevation that hit." +
                if (probs.isNotEmpty()) "\n\n" + probs.joinToString("\n") else "")
            return@BigButton
        }
        cal.skipped = probs
        val mode = cal.velocityMode
        AppState.busy("Calibrating…") {
            runCatching { if (mode) Truing.muzzleVelocity(r, l, b, shot, imp) else Truing.dragScale(r, l, b, shot, imp) }
                .onSuccess { cal.resultForVelocity = mode; cal.result = it }
                .onFailure { e -> AppState.alert("Calibrate", e.message ?: e.toString()) }
        }
    }

    cal.result?.let { res ->
        val toDial = { mil: Double -> Adjust.dial(mil, r.elevationUnit, r.elevationCorrection) }
        val t = shot.ammoTemperatureF
        Header("Result")
        Group {
            if (cal.resultForVelocity) InfoRow("New Muzzle Velocity", velText(res.value), first = true,
                sub = "at ${Num.trim(Units.toDisplay(Quantity.TEMPERATURE, t, st), 0)}${Units.label(Quantity.TEMPERATURE, st)} (was ${velText(Engine.muzzleVelocity(l, t))})")
            else InfoRow("New Drag Scale Factor", Num.fixed(res.value, 4), first = true, sub = "was ${Num.trim(l.dragScaleFactor, 4)}")
            if (cal.skipped.isNotEmpty()) InfoRow("Skipped", cal.skipped.joinToString("\n"))
            InfoRow("Typical remaining error", Num.fixed(toDial(res.rmsBeforeMil), 2) + " → " + Num.fixed(toDial(res.rmsAfterMil), 2) + " " + eu)
            impacts().forEachIndexed { i, im ->
                if (i < res.predictedBefore.size && i < res.predictedAfter.size) InfoRow(distText(im.rangeYd),
                    "actual ${Num.fixed(toDial(im.actualComeUpMil), 2)} · before ${Num.fixed(toDial(res.predictedBefore[i]), 2)} · after ${Num.fixed(toDial(res.predictedAfter[i]), 2)}")
            }
        }
        BigButton("Apply to ammo", Modifier.padding(top = 6.dp)) { confirmApply(cal, res, l, shot) }
    }
}

private fun confirmApply(cal: CalibrateState, res: Truing.Result, l: Load, shot: ShotInputs) {
    val st = AppState.settings
    val t = shot.ammoTemperatureF
    val forVelocity = cal.resultForVelocity
    val updated = if (forVelocity) Calibration.withMv(l, res.value, t) else l.copy(dragScaleFactor = res.value)
    if (forVelocity) Calibration.mvProblem(updated)?.let { err -> AppState.alert("Can't apply", err); return }
    val what = if (forVelocity) {
        val base = if (TempSpeeds.hasTable(l))
            " (every speed in its temperature table moves by the same ${velText(abs(updated.muzzleVelocityFps - l.muzzleVelocityFps))})"
        else if (l.velocityPerDegFps != 0.0)
            " (${velText(updated.muzzleVelocityFps)} at the powder temperature ${Num.trim(Units.toDisplay(Quantity.TEMPERATURE, l.powderTempF, st), 0)}${Units.label(Quantity.TEMPERATURE, st)})" else ""
        "Set the muzzle velocity of \"${l.name}\" to ${velText(res.value)} at this temperature$base?"
    } else "Set the drag scale factor of \"${l.name}\" to ${Num.fixed(res.value, 4)}?"
    val emp = if (l.externalRef?.startsWith(EmpiricalLink.PREFIX) == true && forVelocity)
        "\n\nThis ammo is linked to Empirical Precision: a later refresh may replace the muzzle velocity with Empirical's." else ""
    AppState.confirm("Apply to ammo", what + emp, "Apply") {
        val store = AppState.store
        store.saveLoad(updated)
        val saved = store.loads(updated.rifleId).firstOrNull { it.id == updated.id } ?: updated
        cal.result = null
        AppState.changed()
        AppState.toast("Saved to \"${saved.name}\"", long = true)
    }
}

@Composable
private fun ImpactRow(cal: CalibrateState, i: Int, predicted: String, distErr: String?, actualErr: String?, last: Boolean) {
    val focus = LocalFocusManager.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CellField(cal.distText[i], { cal.distText[i] = it; cal.result = null }, distErr, "Distance ${i + 1}", ImeAction.Next, Modifier.weight(1f)) {
            focus.moveFocus(FocusDirection.Next)
        }
        Row(Modifier.weight(1.3f), verticalAlignment = Alignment.Top) {
            OutlinedButton(
                onClick = {
                    val t = cal.actualText[i].trim()
                    cal.actualText[i] = if (t.startsWith("-")) t.substring(1) else "-$t"
                    cal.result = null
                },
                contentPadding = PaddingValues(0.dp), shape = RoundedCornerShape(10.dp),
                modifier = Modifier.padding(top = 4.dp, end = 4.dp).width(34.dp).height(52.dp).semantics { contentDescription = "Change sign of dialed elevation ${i + 1}" },
            ) { Text("±", fontSize = 18.sp) }
            CellField(cal.actualText[i], { cal.actualText[i] = it; cal.result = null }, actualErr, "Dialed elevation ${i + 1}",
                if (last) ImeAction.Done else ImeAction.Next, Modifier.weight(1f)) {
                if (last) focus.clearFocus() else focus.moveFocus(FocusDirection.Next)
            }
        }
        Text(predicted, Modifier.weight(0.9f).padding(top = 18.dp), fontSize = 18.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CellField(text: String, onText: (String) -> Unit, error: String?, description: String, ime: ImeAction, modifier: Modifier, onIme: () -> Unit) {
    OutlinedTextField(
        value = text,
        onValueChange = { t -> onText(t.filter { it.isDigit() || it == '.' || it == ',' || it == '-' }) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it, fontSize = 12.sp, lineHeight = 14.sp) } },
        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ime),
        keyboardActions = KeyboardActions(onNext = { onIme() }, onDone = { onIme() }),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.semantics { contentDescription = description },
    )
}
