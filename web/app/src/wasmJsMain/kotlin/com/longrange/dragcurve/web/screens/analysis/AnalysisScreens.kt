package com.longrange.dragcurve.web.screens.analysis

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.analysis.HitSim
import com.longrange.dragcurve.analysis.TnfCompare
import com.longrange.dragcurve.model.AppSettings
import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.DragModel
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.ui.calc.BulletSearch
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.Units
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.CustomRow
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.InfoRow
import com.longrange.dragcurve.web.NavRow
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.ScreenFrame
import com.longrange.dragcurve.web.ScreenId
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val HIT_SIM_TITLE = "Hit probability"
internal const val TNF_TITLE = "TNF compare"

private fun pct(p: Double): Long = kotlin.math.floor(p * 100 + 0.5).toLong()

@Composable
fun AnalysisScreen(route: Route) = ScreenFrame(route.id.title, route) {
    AppState.rev
    val n = UiPrefs.tnfEntries.size
    Spacer(Modifier.height(8.dp))
    Group {
        NavRow(HIT_SIM_TITLE, first = true,
            sub = "Your chance of hitting a target at a distance, given how well you know the range, the wind and your velocity, and how well your rifle groups") {
            AppState.open(ScreenId.HIT_SIM)
        }
        NavRow(TNF_TITLE, if (n == 0) "" else "$n",
            sub = "Which ammo bucks the wind best: your saved ammo, bullets at a velocity, or a velocity and BC you type in") {
            AppState.open(ScreenId.TNF_COMPARE)
        }
    }
    EndSpace()
}

private class Gear(val rifle: Rifle, val load: Load, val bullet: Bullet, val title: String)

private fun allAmmo(): List<Gear> {
    val store = AppState.store
    val rifles = store.rifles().associateBy { it.id }
    return store.loads(null).mapNotNull { l ->
        val r = rifles[l.rifleId] ?: return@mapNotNull null
        val b = store.bullet(l.bulletId) ?: return@mapNotNull null
        Gear(r, l, b, "${r.name} · ${l.name}")
    }
}

private fun gearOf(st: HitState, all: List<Gear>): Gear? {
    if (st.useSaved) {
        val sel = Current.resolve(AppState.store)
        return all.firstOrNull { it.load.id == st.loadId } ?: all.firstOrNull { it.load.id == sel.load?.id } ?: all.firstOrNull()
    }
    val b = Bullet(id = "sim", name = "Typed in", diameterIn = st.diameterIn, weightGr = st.weightGr,
        dragModel = if (st.g1) DragModel.G1 else DragModel.G7, bcPoints = listOf(BcPoint(st.bc, 0.0)))
    val r = Rifle(id = "sim", name = "", twistIn = st.twistIn, sightHeightIn = st.sightHeightIn)
    val l = Load(id = "sim", rifleId = "sim", name = "", bulletId = "sim", muzzleVelocityFps = st.mvFps, zeroRangeYd = st.zeroYd)
    return Gear(r, l, b, "Typed in")
}

private sealed class HitOutcome {
    object Working : HitOutcome()
    object NoAmmo : HitOutcome()
    class Failed(val text: String) : HitOutcome()
    class Done(val rep: HitSim.Report, val inputs: HitSim.Inputs, val title: String) : HitOutcome()
}

private class Runs { var n = 0 }

@Composable
fun HitSimScreen(route: Route) = ScreenFrame(HIT_SIM_TITLE, route) {
    val rev = AppState.rev
    val s = AppState.settings
    val st = UiPrefs.hitState
    val all = remember(rev) { allAmmo() }
    val saved = st.useSaved && all.isNotEmpty()
    val g = gearOf(st, all)
    var outcome by remember { mutableStateOf<HitOutcome>(HitOutcome.Working) }
    val runs = remember { Runs() }

    fun update(n: HitState) = UiPrefs.setHitState(n)
    fun updateIn(f: (HitSim.Inputs) -> HitSim.Inputs) = update(st.copy(inputs = f(st.inputs)))

    LaunchedEffect(st, rev, s) {
        val gear = gearOf(st, allAmmo())
        val n = ++runs.n
        if (gear == null) { outcome = HitOutcome.NoAmmo; return@LaunchedEffect }
        outcome = HitOutcome.Working
        delay(600)
        if (n != runs.n) return@LaunchedEffect
        val i = st.inputs
        val shot = AppState.store.lastShot()
        AppState.busy("Simulating the shots…") {
            if (n != runs.n) return@busy
            val rep = runCatching { HitSim.run(gear.rifle, gear.load, gear.bullet, shot, i) }
            if (n != runs.n) return@busy
            outcome = rep.fold({ HitOutcome.Done(it, i, gear.title) }, { HitOutcome.Failed("Can't work this out: ${it.message ?: "check the ammo"}") })
        }
    }

    Header("Ammo")
    Group {
        SegmentedRow("Use", listOf("My ammo", "Type it in"), if (saved) 0 else 1, first = true) { i -> update(st.copy(useSaved = i == 0)) }
        if (saved) {
            val idx = all.indexOfFirst { it.load.id == g?.load?.id }.coerceAtLeast(0)
            PickRow("Ammo", all.map { it.title }, idx, sub = g?.let {
                "${Num.trim(Units.toDisplay(Quantity.VELOCITY, it.load.muzzleVelocityFps, s), 0)} ${Units.label(Quantity.VELOCITY, s)} · zero " +
                    "${Num.trim(Units.toDisplay(Quantity.DISTANCE, it.load.zeroRangeYd, s), 0)} ${Units.label(Quantity.DISTANCE, s)}"
            }) { i -> update(st.copy(loadId = all[i].load.id)) }
        } else {
            if (st.useSaved) InfoRow("No saved ammo yet", "", sub = "Type the ammo in below, or add ammo under My gear.")
            RangedRow("Bullet diameter", Quantity.BULLET_LENGTH, st.diameterIn, 0.1, 0.6, { x -> update(st.copy(diameterIn = x)) })
            RangedRow("Bullet weight", Quantity.WEIGHT, st.weightGr, 10.0, 800.0, { x -> update(st.copy(weightGr = x)) })
            SegmentedRow("BC type", listOf("G7", "G1"), if (st.g1) 1 else 0) { i -> update(st.copy(g1 = i == 1)) }
            RangedRow("BC", Quantity.PLAIN, st.bc, 0.03, 1.5, { x -> update(st.copy(bc = x)) }, decimals = 3)
            RangedRow("Muzzle velocity", Quantity.VELOCITY, st.mvFps, 600.0, 4800.0, { x -> update(st.copy(mvFps = x)) })
            RangedRow("Zero distance", Quantity.DISTANCE, st.zeroYd, 10.0, 1000.0, { x -> update(st.copy(zeroYd = x)) })
            RangedRow("Sight height", Quantity.LENGTH, st.sightHeightIn, 0.0, 6.0, { x -> update(st.copy(sightHeightIn = x)) })
            RangedRow("Twist, 1 in", Quantity.BULLET_LENGTH, st.twistIn, 3.0, 30.0, { x -> update(st.copy(twistIn = x)) }, decimals = 1)
        }
    }

    Header("Target")
    Group {
        RangedRow("Distance", Quantity.DISTANCE, st.inputs.rangeYd, 50.0, 3000.0, { r -> updateIn { it.copy(rangeYd = r) } }, first = true)
        RangedRow("Width", Quantity.LENGTH, st.inputs.targetWidthIn, 0.25, 400.0, { w -> updateIn { it.copy(targetWidthIn = w) } })
        RangedRow("Height", Quantity.LENGTH, st.inputs.targetHeightIn, 0.25, 400.0, { h -> updateIn { it.copy(targetHeightIn = h) } })
        SegmentedRow("Shape", listOf("Rectangle", "Round"), if (st.inputs.round) 1 else 0) { i -> updateIn { it.copy(round = i == 1) } }
    }

    Header("The wind you call")
    Group {
        RangedRow("Speed", Quantity.SPEED, st.inputs.windMph, 0.0, 60.0, { w -> updateIn { it.copy(windMph = w) } }, first = true)
        val clocks = (0 until 12).map { h ->
            val c = if (h == 0) 12 else h
            "$c o'clock" + when (h) { 0 -> " (head wind)"; 3 -> " (from the right)"; 6 -> " (tail wind)"; 9 -> " (from the left)"; else -> "" }
        }
        val sel = (kotlin.math.round((((st.inputs.windFromDeg % 360) + 360) % 360) / 30.0).toInt()) % 12
        PickRow("From", clocks, sel, onPick = { h -> updateIn { it.copy(windFromDeg = h * 30.0) } })
    }

    Header("How far off you might be")
    Note("Each is one standard deviation: about two shots in three are within it.")
    Group {
        RangedRow("Velocity spread (SD)", Quantity.VELOCITY, st.inputs.mvSdFps, 0.0, 100.0, { x -> updateIn { it.copy(mvSdFps = x) } }, first = true)
        RangedRow("BC, ± %", Quantity.PLAIN, st.inputs.bcSdPct, 0.0, 20.0, { x -> updateIn { it.copy(bcSdPct = x) } }, decimals = 1)
        RangedRow("Range, ±", Quantity.DISTANCE, st.inputs.rangeSdYd, 0.0, 200.0, { x -> updateIn { it.copy(rangeSdYd = x) } })
        RangedRow("Wind speed, ±", Quantity.SPEED, st.inputs.windSpeedSdMph, 0.0, 30.0, { x -> updateIn { it.copy(windSpeedSdMph = x) } })
        RangedRow("Wind direction, ±", Quantity.ANGLE, st.inputs.windDirSdDeg, 0.0, 90.0, { x -> updateIn { it.copy(windDirSdDeg = x) } }, decimals = 0,
            sub = "Matters most in a quartering wind; little in a full-value 3 or 9 o'clock wind")
        RangedRow("Group size, MOA", Quantity.PLAIN, st.inputs.groupMoa, 0.0, 10.0, { x -> updateIn { it.copy(groupMoa = x) } },
            decimals = 2, sub = "Your rifle and ammo's typical 5-shot group")
        RangedRow("Aim, ± MOA", Quantity.PLAIN, st.inputs.aimSdMoa, 0.0, 10.0, { x -> updateIn { it.copy(aimSdMoa = x) } },
            decimals = 2, sub = "How steady you hold, from your position")
    }

    val o = outcome
    Header("Result")
    Group {
        CustomRow(first = true) {
            val big = if (o is HitOutcome.Done) "${pct(o.rep.main.probability)}%" else "—"
            Text(big, Modifier.fillMaxWidth().padding(top = 4.dp).semantics {
                if (o is HitOutcome.Done) contentDescription = "Hit chance ${pct(o.rep.main.probability)} percent"
            }, fontSize = 44.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
            val sub = when (o) {
                HitOutcome.Working -> "Working it out…"
                HitOutcome.NoAmmo -> "Pick or type in the ammo first."
                is HitOutcome.Failed -> o.text
                is HitOutcome.Done -> {
                    val r = o.rep.main
                    val i = o.inputs
                    "hit chance at ${shown(Quantity.DISTANCE, i.rangeYd, 0)} · ${grouped(r.hits)} of ${grouped(r.shots)} simulated shots\n" +
                        "${shown(Quantity.LENGTH, i.targetWidthIn, 1)} × ${shown(Quantity.LENGTH, i.targetHeightIn, 1)} ${if (i.round) "round target" else "target"} · ${o.title}"
                }
            }
            Text(sub, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (o is HitOutcome.Done) {
                val r = o.rep.main
                TargetPlot(o.inputs.targetWidthIn, o.inputs.targetHeightIn, o.inputs.round, r.impacts, r.hitFlags, r.sdHIn, r.sdVIn,
                    Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp).height(300.dp))
            }
        }
    }
    Header("What spreads the shots")
    Group {
        CustomRow(first = true) {
            if (o is HitOutcome.Done) Causes(o.rep.main.causes, s)
        }
    }
    Header("Hit chance by distance")
    Group {
        CustomRow(first = true) {
            if (o is HitOutcome.Done) HitChart(
                o.rep.chart.map { Units.toDisplay(Quantity.DISTANCE, it.first, s) to it.second },
                Units.toDisplay(Quantity.DISTANCE, o.inputs.rangeYd, s), Units.label(Quantity.DISTANCE, s),
                Modifier.fillMaxWidth().height(220.dp),
            )
            else Spacer(Modifier.height(220.dp))
        }
    }
    val a = AppState.store.lastShot().atmosphere
    Note("Every simulated shot is dialled for the distance and wind you call, then lands off centre by a random draw of the errors above. " +
        "A shot counts as a hit when the bullet touches the target. Weather comes from the Calculator: " +
        "${Num.trim(Units.toDisplay(Quantity.TEMPERATURE, a.temperatureF, s), 0)}${Units.label(Quantity.TEMPERATURE, s)}, " +
        "${Num.trim(Units.toDisplay(Quantity.PRESSURE, a.pressureInHg, s), Units.decimals(Quantity.PRESSURE, s))} ${Units.label(Quantity.PRESSURE, s)}, " +
        "${Num.trim(Units.toDisplay(Quantity.ALTITUDE, a.altitudeFt, s), 0)} ${Units.label(Quantity.ALTITUDE, s)}.")
    EndSpace()
}

private fun len(inches: Double, s: AppSettings, dec: Int = 1) =
    "${Num.trim(Units.toDisplay(Quantity.LENGTH, inches, s), dec)} ${Units.label(Quantity.LENGTH, s)}"

@Composable
private fun Causes(causes: List<HitSim.Cause>, s: AppSettings) {
    val top = causes.firstOrNull()?.totalIn?.takeIf { it > 0 } ?: 1.0
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    for (c in causes) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.name, Modifier.weight(1f), fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                val tiny = Units.toDisplay(Quantity.LENGTH, c.totalIn, s) < 0.05
                val parts = if (tiny) listOf("under 0.1 ${Units.label(Quantity.LENGTH, s)}") else buildList {
                    if (c.vIn >= 0.05 * c.totalIn) add("↕ ${len(c.vIn, s)}")
                    if (c.hIn >= 0.05 * c.totalIn) add("↔ ${len(c.hIn, s)}")
                }
                Text(parts.joinToString("  "), fontSize = 15.sp, color = muted)
            }
            Bar((c.totalIn / top).toFloat(), MaterialTheme.colorScheme.primary, Modifier.padding(top = 4.dp), height = 8.dp)
            if (c.note.isNotEmpty()) Text(c.note, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = muted)
        }
    }
    Text("Typical miss from each cause at the target (about one standard deviation), up and down ↕ and side to side ↔. The biggest one is where to improve.",
        Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = muted)
}

@Composable
private fun TargetPlot(
    w: Double, h: Double, round: Boolean, pts: List<Pair<Double, Double>>, hits: List<Boolean>, sdH: Double, sdV: Double, modifier: Modifier,
) {
    val fill = MaterialTheme.colorScheme.surfaceContainerHighest
    val outline = MaterialTheme.colorScheme.outline
    val axis = MaterialTheme.colorScheme.outlineVariant
    val hitC = MaterialTheme.colorScheme.primary
    val missC = MaterialTheme.colorScheme.error
    Canvas(modifier.semantics { contentDescription = "Target with ${pts.size} simulated impacts, ${hits.count { it }} hits" }) {
        val cx = size.width / 2f; val cy = size.height / 2f
        val half = max(max(w, h) / 2 * 1.15, 2.6 * max(sdH, sdV))
        val k = ((min(size.width, size.height) / 2f - 4f) / half).toFloat()
        val tl = Offset(cx - (w / 2 * k).toFloat(), cy - (h / 2 * k).toFloat())
        val sz = Size((w * k).toFloat(), (h * k).toFloat())
        if (round) drawOval(fill, tl, sz) else drawRect(fill, tl, sz)
        val stroke = Stroke(width = 2.dp.toPx())
        if (round) drawOval(outline, tl, sz, style = stroke) else drawRect(outline, tl, sz, style = stroke)
        drawLine(axis, Offset(0f, cy), Offset(size.width, cy), 1f)
        drawLine(axis, Offset(cx, 0f), Offset(cx, size.height), 1f)
        val r = 2.dp.toPx() + 0.5f
        pts.forEachIndexed { i, (x, y) ->
            drawCircle(if (hits.getOrElse(i) { false }) hitC else missC, r, Offset(cx + (x * k).toFloat(), cy - (y * k).toFloat()), alpha = 190f / 255f)
        }
    }
}

@Composable
private fun HitChart(pts: List<Pair<Double, Double>>, mark: Double, unit: String, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val line = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val style = TextStyle(fontSize = 12.sp)
    Canvas(modifier.semantics {
        contentDescription = pts.joinToString(", ") { "${it.first.toInt()} $unit ${pct(it.second)} percent" }
    }) {
        if (pts.size < 2) return@Canvas
        val text = 12.sp.toPx()
        fun DrawScope.label(t: String, x: Float, baseline: Float, align: Int, color: Color) {
            val l = measurer.measure(t, style.copy(color = color))
            val left = when (align) { -1 -> x; 0 -> x - l.size.width / 2f; else -> x - l.size.width }
            drawText(l, topLeft = Offset(left, baseline - l.firstBaseline))
        }
        val left = measurer.measure("100%", style).size.width + 8.dp.toPx()
        val bottom = size.height - text * 1.8f
        val top = text
        val right = size.width - 12.dp.toPx()
        val x0 = pts.first().first; val x1 = pts.last().first
        fun x(v: Double) = (left + (v - x0) / (x1 - x0) * (right - left)).toFloat()
        fun y(p: Double) = (bottom - p * (bottom - top)).toFloat()
        for (p in listOf(0.0, 0.5, 1.0)) {
            drawLine(grid, Offset(left, y(p)), Offset(right, y(p)), 1f)
            label("${(p * 100).toInt()}%", left - 6.dp.toPx(), y(p) + text / 3, 1, muted)
        }
        val ticks = listOf(x0, (x0 + x1) / 2, x1)
        ticks.forEachIndexed { i, t ->
            label("${kotlin.math.round(t).toLong()} ${if (i == 2) unit else ""}".trim(), x(t), size.height - text * 0.3f, i - 1, muted)
        }
        val path = Path()
        pts.forEachIndexed { i, (d, p) -> if (i == 0) path.moveTo(x(d), y(p)) else path.lineTo(x(d), y(p)) }
        drawPath(path, line, style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round))
        val m = pts.minByOrNull { abs(it.first - mark) } ?: return@Canvas
        drawCircle(line, 6.dp.toPx(), Offset(x(m.first), y(m.second)))
        val ly = if (y(m.second) - 12.dp.toPx() < top) y(m.second) + text + 8.dp.toPx() else y(m.second) - 12.dp.toPx()
        label("${pct(m.second)}%", x(m.first).coerceIn(left + text, right - text), ly, 0, ink)
    }
}

private val tnfCalc = TnfCompare.Calc()

private fun tnfFlight(e: TnfCompare.Entry, s: AppSettings): TnfCompare.Flight? {
    val store = AppState.store
    fun mvText(v: Double) = "${Num.trim(Units.toDisplay(Quantity.VELOCITY, v, s), 0)} ${Units.label(Quantity.VELOCITY, s)}"
    return when (e.kind) {
        TnfCompare.Kind.CUSTOM -> {
            val mv = e.mvFps ?: return null
            TnfCompare.customFlight(e.label, mv, e.g7Bc ?: return null).copy(subtitle = "Typed in at ${mvText(mv)}")
        }
        TnfCompare.Kind.BULLET -> {
            val b = store.bullet(e.refId) ?: return null
            val mv = e.mvFps ?: return null
            TnfCompare.Flight(BulletSearch.title(b), "Bullet at ${mvText(mv)}", b, TnfCompare.load(b, mv))
        }
        TnfCompare.Kind.AMMO -> {
            val l = store.loads(null).firstOrNull { it.id == e.refId } ?: return null
            val b = store.bullet(l.bulletId) ?: return null
            val r = store.rifles().firstOrNull { it.id == l.rifleId }
            TnfCompare.Flight(l.name, listOfNotNull(r?.name, "ammo at ${mvText(l.muzzleVelocityFps)}").joinToString(" · "), b, l)
        }
    }
}

private fun tnfEntries(): List<TnfCompare.Entry> = UiPrefs.tnfEntries
private fun tnfRef(entries: List<TnfCompare.Entry>): Int = UiPrefs.tnfReference.takeIf { it in entries.indices } ?: -1

private fun tnfAdd(e: TnfCompare.Entry) {
    val entries = tnfEntries()
    if (entries.size >= TnfCompare.MAX_ENTRIES) return
    UiPrefs.setTnf(entries + e, tnfRef(entries))
}

private fun tnfReplace(i: Int, e: TnfCompare.Entry) {
    val entries = tnfEntries()
    if (i !in entries.indices) return
    UiPrefs.setTnf(entries.toMutableList().also { it[i] = e }, tnfRef(entries))
}

private fun tnfRemove(i: Int) {
    val entries = tnfEntries()
    val ref = tnfRef(entries)
    UiPrefs.setTnf(entries.filterIndexed { j, _ -> j != i }, when { ref == i -> -1; ref > i -> ref - 1; else -> ref })
}

private class TnfRuns { var n = 0 }

@Composable
fun TnfCompareScreen(route: Route) = ScreenFrame(TNF_TITLE, route) {
    val rev = AppState.rev
    val s = AppState.settings
    val entries = tnfEntries()
    val ref = tnfRef(entries)
    var rows by remember { mutableStateOf<List<TnfCompare.Row>?>(null) }
    val runs = remember { TnfRuns() }

    LaunchedEffect(entries, ref, rev, s) {
        val n = ++runs.n
        rows = null
        delay(50)
        if (n != runs.n) return@LaunchedEffect
        val flights = entries.associateWith { tnfFlight(it, s) }
        val out = runCatching { TnfCompare.compare(entries, { flights[it] }, tnfCalc, ref.takeIf { it >= 0 }) }.getOrNull()
        if (n == runs.n) rows = out ?: emptyList()
    }

    Note("TNF = muzzle velocity × G7 BC. The higher it is, the less the wind moves the bullet. " +
        "Ammo with several BCs, a G1 BC or a drag curve gets the single G7 BC that drifts the same at 1000 yd.")
    Group {
        NavRow(TnfCompare.ABOUT_TITLE, first = true, sub = "Where TNF comes from and how to read it") {
            AppState.alert(TnfCompare.ABOUT_TITLE, TnfCompare.ABOUT)
        }
    }
    val ranked = rows?.takeIf { it.size == entries.size }?.let { TnfCompare.byTnf(it) }
    val order = ranked?.map { it.index } ?: entries.indices.toList()
    if (entries.size >= 2) {
        Group {
            val names = order.mapIndexed { k, i -> "${k + 1}. " + (rows?.getOrNull(i)?.title ?: entries[i].label.ifBlank { entries[i].kind.name.lowercase() }) }
            PickRow("Compare against", listOf("Highest TNF") + names, if (ref < 0) 0 else order.indexOf(ref) + 1, first = true, onPick = { k ->
                UiPrefs.setTnf(entries, if (k == 0) -1 else order[k - 1])
            })
        }
    }
    if (entries.isEmpty()) Note("Nothing to compare yet. Add your saved ammo, a bullet at a velocity, or type in a velocity and BC.")
    else if (ranked == null) Note("Working it out…")
    else {
        val maxTnf = ranked.mapNotNull { it.tnf }.maxOrNull() ?: 1.0
        val maxDrift = ranked.mapNotNull { it.driftMil }.maxOrNull() ?: 1.0
        ranked.forEachIndexed { k, r -> TnfCard(k, r, maxTnf, maxDrift, entries.size, s) }
    }
    Header("Add")
    val full = entries.size >= TnfCompare.MAX_ENTRIES
    if (full) Note("The list is full (${TnfCompare.MAX_ENTRIES}). Remove one to add another.")
    else Group {
        NavRow("My saved ammo", first = true, sub = "Pick one or more") { pickAmmo() }
        NavRow("A bullet at a muzzle velocity", sub = "From your bullet library or your own bullets") {
            AppState.open(ScreenId.BULLET_LIBRARY, "pick" to "true") { id ->
                val b = id?.let { AppState.store.bullet(it) } ?: return@open
                val mv = AppState.store.loads(null).firstOrNull { it.bulletId == b.id }?.muzzleVelocityFps ?: 2800.0
                askMv("Muzzle velocity for ${BulletSearch.title(b)}", mv) { v -> tnfAdd(TnfCompare.Entry(TnfCompare.Kind.BULLET, refId = b.id, mvFps = v)) }
            }
        }
        NavRow("Type in a velocity and BC", sub = "Any TNF profile: a name, muzzle velocity and G7 BC") { askCustom(null) }
    }
    EndSpace()
}

@Composable
private fun TnfCard(rank: Int, r: TnfCompare.Row, maxTnf: Double, maxDrift: Double, count: Int, s: AppSettings) {
    val i = r.index
    val tnf = r.tnf
    val drift = r.driftMil
    val dTnf = r.deltaTnf
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    Spacer(Modifier.height(6.dp))
    Group {
        CustomRow(first = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${rank + 1}. ${r.title}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ink)
                    if (r.subtitle.isNotEmpty()) Text(r.subtitle, fontSize = 14.sp, color = muted)
                }
                if (tnf != null) Text(fmt(tnf, 0), Modifier.padding(start = 8.dp).semantics { contentDescription = "TNF ${fmt(tnf, 0)}" },
                    fontSize = 30.sp, fontWeight = FontWeight.Bold, color = ink)
            }
            if (r.problem.isNotEmpty()) Text(r.problem, fontSize = 15.sp, color = MaterialTheme.colorScheme.error)
            if (tnf != null && drift != null) {
                val bc = "G7 BC ${fmt(r.g7Bc!!, 3)}" + if (r.bcIsEquivalent) " (1000-yd equivalent)" else ""
                val delta = when {
                    r.isReference -> if (count > 1) "the reference" else ""
                    dTnf != null -> "${if (dTnf >= 0) "+" else "−"}${fmt(abs(dTnf), 0)} TNF vs the reference"
                    else -> ""
                }
                Text(listOf(bc, delta).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.padding(top = 6.dp), fontSize = 15.sp, color = ink)
                val inches = drift * 36.0
                Text("Wind drift at 1000 yd, 10 mph full value: ${fmt(drift, 2)} mil (${Num.trim(Units.toDisplay(Quantity.LENGTH, inches, s), 1)} ${Units.label(Quantity.LENGTH, s)})",
                    fontSize = 15.sp, color = ink)
                if (!r.isReference) {
                    val m = when (val mm = r.matchMv) {
                        is TnfCompare.MatchMv.At -> "${Num.trim(Units.toDisplay(Quantity.VELOCITY, ceil(mm.mvFps / 10) * 10, s), 0)} ${Units.label(Quantity.VELOCITY, s)}"
                        TnfCompare.MatchMv.AboveMax -> "more than ${Num.trim(Units.toDisplay(Quantity.VELOCITY, TnfCompare.MV_HIGH, s), 0)} ${Units.label(Quantity.VELOCITY, s)}"
                        TnfCompare.MatchMv.NotAvailable -> null
                    }
                    if (m != null) Text("To drift as little as the reference it needs $m", fontSize = 15.sp, color = muted)
                }
                @Composable
                fun bar(label: String, f: Double, color: Color) = Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.width(48.dp), fontSize = 13.sp, color = muted)
                    Bar(f.toFloat(), color, Modifier.weight(1f))
                }
                bar("TNF", tnf / maxTnf, if (r.isReference) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary)
                bar("Drift", drift / maxDrift, MaterialTheme.colorScheme.tertiary)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                val e = r.entry
                when (e.kind) {
                    TnfCompare.Kind.BULLET -> TextButton(onClick = {
                        askMv("Muzzle velocity", e.mvFps ?: 2800.0) { v -> tnfReplace(i, e.copy(mvFps = v)) }
                    }) { Text("Change velocity") }
                    TnfCompare.Kind.CUSTOM -> TextButton(onClick = { askCustom(i) }) { Text("Edit") }
                    TnfCompare.Kind.AMMO -> {}
                }
                TextButton(onClick = { tnfRemove(i) }) { Text("Remove") }
            }
        }
    }
}

private fun pickAmmo() {
    val store = AppState.store
    val rifles = store.rifles().associateBy { it.id }
    val loads = store.loads(null).filter { it.rifleId in rifles }
    if (loads.isEmpty()) { AppState.alert("No saved ammo", "Add ammo under My gear first, or type in a velocity and BC."); return }
    val have = tnfEntries().filter { it.kind == TnfCompare.Kind.AMMO }.map { it.refId }.toSet()
    val labels = loads.map { "${rifles[it.rifleId]?.name} · ${it.name}" }
    AppState.show(Dialog.Custom {
        val checked = remember { mutableStateListOf<Boolean>().apply { addAll(loads.map { it.id in have }) } }
        AlertDialog(
            onDismissRequest = { AppState.dismiss() },
            title = { Text("Saved ammo to compare") },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    labels.forEachIndexed { j, label ->
                        Row(Modifier.fillMaxWidth().clickable { checked[j] = !checked[j] }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = checked[j], onCheckedChange = { checked[j] = it })
                            Text(label, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    AppState.dismiss()
                    val entries = tnfEntries()
                    val new = loads.filterIndexed { j, l -> checked[j] && l.id !in have }.map { TnfCompare.Entry(TnfCompare.Kind.AMMO, refId = it.id) }
                    val room = TnfCompare.MAX_ENTRIES - entries.size
                    UiPrefs.setTnf(entries + new.take(room.coerceAtLeast(0)), tnfRef(entries))
                    if (new.size > room) AppState.alert("List full", "Only ${TnfCompare.MAX_ENTRIES} can be compared at once; ${new.size - room} were not added.")
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { AppState.dismiss() }) { Text("Cancel") } },
        )
    })
}

private fun velocityOk(v: Double?): Boolean = v != null && v >= 600 && v <= 4800

private fun askMv(title: String, mvFps: Double, onOk: (Double) -> Unit) {
    val s = AppState.settings
    val unit = Units.label(Quantity.VELOCITY, s)
    AppState.input(title, "Muzzle velocity, $unit", Num.trim(Units.toDisplay(Quantity.VELOCITY, mvFps, s), Units.decimals(Quantity.VELOCITY, s)),
        numeric = true) { text ->
        val v = Num.parse(text)?.let { Units.fromDisplay(Quantity.VELOCITY, it, s) }
        if (!velocityOk(v)) AppState.alert("Muzzle velocity", "Type a velocity between 600 and 4800 fps.") else onOk(v!!)
    }
}

private fun askCustom(index: Int?) {
    val s = AppState.settings
    val old = index?.let { tnfEntries().getOrNull(it) }
    val unit = Units.label(Quantity.VELOCITY, s)
    AppState.show(Dialog.Custom {
        var name by remember { mutableStateOf(old?.label.orEmpty()) }
        var mv by remember { mutableStateOf(old?.mvFps?.let { Num.trim(Units.toDisplay(Quantity.VELOCITY, it, s), Units.decimals(Quantity.VELOCITY, s)) }.orEmpty()) }
        var bc by remember { mutableStateOf(old?.g7Bc?.let { fmt(it, 3) }.orEmpty()) }
        AlertDialog(
            onDismissRequest = { AppState.dismiss() },
            title = { Text(if (old == null) "Type in a TNF profile" else "Edit") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, placeholder = { Text("e.g. 6.5 PRC 147") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(mv, { mv = it }, label = { Text("Muzzle velocity, $unit") }, placeholder = { Text(unit) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(bc, { bc = it }, label = { Text("G7 BC") }, placeholder = { Text("e.g. 0.351") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    AppState.dismiss()
                    val v = Num.parse(mv)?.let { Units.fromDisplay(Quantity.VELOCITY, it, s) }
                    val b = Num.parse(bc)
                    when {
                        !velocityOk(v) -> AppState.alert("Muzzle velocity", "Type a velocity between 600 and 4800 fps.")
                        b == null || b < 0.03 || b > 1.5 -> AppState.alert("G7 BC", "Type a G7 BC between 0.03 and 1.5 (most rifle bullets are 0.2–0.4).")
                        else -> {
                            val e = TnfCompare.Entry(TnfCompare.Kind.CUSTOM, label = name.trim(), mvFps = v, g7Bc = b)
                            if (index == null) tnfAdd(e) else tnfReplace(index, e)
                        }
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { AppState.dismiss() }) { Text("Cancel") } },
        )
    })
}
