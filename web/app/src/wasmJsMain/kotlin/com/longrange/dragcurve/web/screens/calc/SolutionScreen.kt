package com.longrange.dragcurve.web.screens.calc

import androidx.compose.ui.graphics.luminance
import com.longrange.dragcurve.engine.TempSpeeds
import com.longrange.dragcurve.ui.calc.AmmoTempText
import com.longrange.dragcurve.ui.calc.SpeedBand
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.engine.Engine
import com.longrange.dragcurve.engine.Solution
import com.longrange.dragcurve.engine.clicks
import com.longrange.dragcurve.engine.milTo
import com.longrange.dragcurve.model.AppSettings
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.model.ShotInputs
import com.longrange.dragcurve.ui.calc.Adjust
import com.longrange.dragcurve.ui.calc.BcSelection
import com.longrange.dragcurve.ui.calc.CalcGuard
import com.longrange.dragcurve.ui.calc.DragSource
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.Units
import com.longrange.dragcurve.ui.calc.WindText
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.Icons
import com.longrange.dragcurve.web.InfoRow
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.SafeArea
import com.longrange.dragcurve.web.ScreenFrame
import com.longrange.dragcurve.web.ToolbarIcon
import com.longrange.dragcurve.web.sky
import kotlin.math.abs

private const val MAX_TABLE_ROWS = 400.0
private val TAB_TITLES = listOf("Solution", "Table", "Target Card", "Calibrate")
private val TAB_ICONS: List<ImageVector> get() = listOf(Icons.target, Icons.table, Icons.card, Icons.wrench)

@Composable
fun SolutionScreen(route: Route) {
    val store = AppState.store
    val st = AppState.settings
    val rev = AppState.rev
    val onTop = AppState.stack.lastOrNull() === route
    val sel = remember(rev, onTop) { Selected.resolve(store) }
    var shot by remember { mutableStateOf(store.lastShot()) }
    LaunchedEffect(onTop) { if (onTop) shot = store.lastShot() }
    var tab by remember { mutableStateOf(if (route.arg("tab") == "calibrate") 3 else 0) }
    val cal = remember { CalibrateState() }
    val cards = remember { CardState() }
    var tableText by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }

    val r = sel.rifle; val l = sel.load; val b = sel.bullet
    LaunchedEffect(sel.complete, onTop) { if (!sel.complete && onTop) AppState.back() }
    if (r == null || l == null || b == null) { ScreenFrame(TAB_TITLES[tab], route) {}; return }
    val problem = CalcGuard.problem(r, l, b)
    LaunchedEffect(problem, onTop) {
        if (problem != null && onTop && tab < 2) AppState.alert("Can't calculate", problem) { if (AppState.top === route) AppState.back() }
    }

    fun updateShot(f: ShotInputs.() -> ShotInputs) {
        shot = shot.f()
        store.saveLastShot(shot)
    }

    val anyCard = remember(rev, r.id, l.id, cards.selectedId) { cards.current(r, l) != null }
    val hasCard = tab == 2 && anyCard
    ScreenFrame(
        TAB_TITLES[tab], route,
        actions = {
            if (tab == 1 || hasCard) ToolbarIcon(Icons.share, "Share") {
                val text = if (tab == 2) cards.shareText else tableText
                if (text.isNotEmpty()) Browser.shareText("Skyward Ballistics — ${r.name} / ${l.name}", text) { res ->
                    if (res.startsWith("copied")) AppState.toast("Copied")
                }
            }
            if (tab == 2) Box {
                ToolbarIcon(Icons.moreVert, "More options") { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("New card") }, onClick = { menu = false; cards.newCard(r, l) })
                    if (hasCard) {
                        DropdownMenuItem(text = { Text("Rename card") }, onClick = { menu = false; cards.renameCard(r, l) })
                        DropdownMenuItem(text = { Text("Delete card") }, onClick = { menu = false; cards.deleteCard(r, l) })
                    }
                }
            }
        },
        bottom = { SolutionTabs(tab) { tab = it } },
    ) {
        when (tab) {
            0 -> if (problem == null) SolutionTab(r, l, b, shot, st) { updateShot(it) } else Note(problem)
            1 -> if (problem == null) TableTab(r, l, b, shot, st) { tableText = it } else Note(problem)
            2 -> TargetCardPanel(cards, r, l, b, shot)
            else -> CalibratePanel(cal, r, l, b, shot)
        }
        EndSpace()
    }
}

@Composable
private fun SolutionTabs(tab: Int, onTab: (Int) -> Unit) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest, tonalElevation = 0.dp,
        modifier = Modifier.padding(bottom = SafeArea.bottom)) {
        TAB_TITLES.forEachIndexed { i, t ->
            NavigationBarItem(
                selected = i == tab, onClick = { onTab(i) },
                icon = { Icon(TAB_ICONS[i], contentDescription = null, modifier = Modifier.size(26.dp)) },
                label = { Text(t, style = MaterialTheme.typography.labelMedium, fontWeight = if (i == tab) FontWeight.Bold else null, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(indicatorColor = sky.accent, selectedIconColor = sky.onAccent),
            )
        }
    }
}

private fun dragLabel(l: Load, b: Bullet, shot: ShotInputs, st: AppSettings): String {
    val src = BcSelection.detect(l, b)
    val season = BcSelection.resolvedSeason(l, b, shot.atmosphere.temperatureF)
    val base = when {
        src == DragSource.CURVE -> "Measured drag curve"
        season != null -> "G7 $season rows" + if (l.bcSeason == "auto") " (auto at ${Num.trim(Units.toDisplay(Quantity.TEMPERATURE, shot.atmosphere.temperatureF, st), 0)}${Units.label(Quantity.TEMPERATURE, st)})" else ""
        else -> {
            val rows = l.bcPointsOverride ?: b.bcPoints
            val m = l.dragModelOverride ?: b.dragModel
            if (rows.size == 1) "$m ${Num.trim(rows[0].bc, 3)}" else "$m, ${rows.size} BCs"
        }
    }
    return if (l.dragScaleFactor != 1.0) "$base × ${Num.trim(l.dragScaleFactor, 3)}" else base
}

@Composable
private fun SolutionTab(r: Rifle, l: Load, b: Bullet, shot: ShotInputs, st: AppSettings, update: (ShotInputs.() -> ShotInputs) -> Unit) {
    val result = remember(r, l, b, shot, st) {
        runCatching { Engine.solve(r, l, b, shot, maxRangeYd = shot.distanceYd, stepYd = shot.distanceYd.coerceAtLeast(1.0)) }
    }
    val sol = result.getOrNull()
    LaunchedEffect(result) { result.exceptionOrNull()?.let { e -> AppState.alert("Can't calculate", e.message ?: e.toString()) } }
    if (sol == null) return
    val row = sol.at(shot.distanceYd)

    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 6.dp)) {
        Chip("Speed at target", velText(row.velocityFps), Modifier.weight(1f))
        Chip("Energy at target", Num.trim(Units.toDisplay(Quantity.ENERGY, row.energyFtLb, st), 0) + " " + Units.label(Quantity.ENERGY, st), Modifier.weight(1f))
        Chip("Flight time", Num.fixed(row.tofS, 2) + " s", Modifier.weight(1f))
    }
    Text("${distText(shot.distanceYd)} · ${r.name} · ${l.name}", Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
        textAlign = TextAlign.Center, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

    val pm = st.usePlusMinus; val prec = st.outputPrecision
    val eu = r.elevationUnit; val wu = r.windageUnit
    val elevVal = Adjust.dial(row.comeUpMil, eu, r.elevationCorrection)
    val elevClicks = clicks(row.comeUpMil, eu, r.elevationClick, r.elevationCorrection)
    val windVal = Adjust.dial(row.windageMil, wu, r.windageCorrection)
    val windClicks = clicks(row.windageMil, wu, r.windageClick, r.windageCorrection)
    val leadVal = milTo(wu, row.leadMil)
    val leadClicks = clicks(row.leadMil, wu, r.windageClick, 1.0)

    Column(Modifier.padding(horizontal = 8.dp)) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            BigCard("ELEVATION", Adjust.text(elevVal, Adjust.Axis.ELEVATION, prec, r.elevationClick, pm), Adjust.unitLabel(eu),
                Adjust.clicksText(elevClicks, Adjust.Axis.ELEVATION, pm), sky.elevation, Modifier.weight(1f))
            BigCard(if (shot.windSpeed2Mph > 0) "WINDAGE 1" else "WINDAGE", Adjust.text(windVal, Adjust.Axis.WINDAGE, prec, r.windageClick, pm),
                Adjust.unitLabel(wu), Adjust.clicksText(windClicks, Adjust.Axis.WINDAGE, pm), sky.windage, Modifier.weight(1f))
        }
        val w2 = row.windage2Mil?.takeIf { shot.windSpeed2Mph > 0 }
        if (shot.targetSpeedMph != 0.0 || w2 != null) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                BigCard("LEAD (MOVING TARGET)", Adjust.text(leadVal, Adjust.Axis.WINDAGE, prec, r.windageClick, pm), Adjust.unitLabel(wu),
                    Adjust.clicksText(leadClicks, Adjust.Axis.WINDAGE, pm), sky.lead, Modifier.weight(1f))
                if (w2 != null) {
                    val v = Adjust.dial(w2, wu, r.windageCorrection)
                    BigCard("WINDAGE 2", Adjust.text(v, Adjust.Axis.WINDAGE, prec, r.windageClick, pm), Adjust.unitLabel(wu),
                        Adjust.clicksText(clicks(w2, wu, r.windageClick, r.windageCorrection), Adjust.Axis.WINDAGE, pm), sky.windage2, Modifier.weight(1f))
                } else Spacer(Modifier.weight(1f))
            }
        }
    }

    Header("Change the shot")
    Group {
        ValueStepper("Distance", distText(shot.distanceYd), first = true) { dir ->
            val stepDisp = Units.toDisplay(Quantity.DISTANCE, st.solutionStepYd.coerceAtLeast(0.1), st)
            val cur = Units.toDisplay(Quantity.DISTANCE, shot.distanceYd, st)
            val yd = Units.fromDisplay(Quantity.DISTANCE, (rint(cur / stepDisp) + dir) * stepDisp, st)
            if (yd > 0 && yd <= 5000) update { copy(distanceYd = yd) }
        }
        ValueStepper("Wind speed", speedText(shot.windSpeed1Mph)) { dir ->
            val cur = Units.toDisplay(Quantity.SPEED, shot.windSpeed1Mph, st)
            val next = (rint(cur) + dir).coerceAtLeast(0.0)
            update { copy(windSpeed1Mph = Units.fromDisplay(Quantity.SPEED, next, st)) }
        }
        ValueStepper("Wind angle", Num.trim(shot.windAngleDeg, 0) + "° · " + WindText.clock(shot.windAngleDeg)) { dir ->
            val next = WindText.normalize((rint(shot.windAngleDeg / 30.0) + dir) * 30.0)
            update { copy(windAngleDeg = next) }
        }
    }

    val len = Quantity.LENGTH
    fun inches(v: Double) = Num.fixed(Units.toDisplay(len, v, st), if (Units.metric(len, st)) 1 else 2) + " " + Units.label(len, st)
    Header("Details")
    Group {
        InfoRow("Muzzle velocity", velText(sol.muzzleVelocityFps), first = true,
            sub = when {
                TempSpeeds.hasTable(l) -> "from the ammo's temperature table, at " +
                    AmmoTempText.temp(shot.ammoTemperatureF, st) + if (shot.ammoTempF != null) " (ammo temperature)" else ""
                l.velocityPerDegFps != 0.0 -> "adjusted for powder temperature, at " +
                    AmmoTempText.temp(shot.ammoTemperatureF, st) + if (shot.ammoTempF != null) " (ammo temperature)" else ""
                else -> null
            })
        InfoRow("Drag data used", dragLabel(l, b, shot, st))
        InfoRow("Mach at target", Num.fixed(row.mach, 2), sub = "Bullet speed compared with the speed of sound")
        val sgText = Num.fixed(sol.stabilityMuzzle, 2) + when { sol.stabilityMuzzle < 1.0 -> " not stable"; sol.stabilityMuzzle < 1.4 -> " borderline"; else -> "" }
        ValueRow("Bullet stability (Sg)", sgText, color = if (sol.stabilityMuzzle < 1.4) sky.warn else null)
        InfoRow("Slows to Mach 1.2 at", sol.transonicYd?.let { distText(it) } ?: "beyond this distance")
        InfoRow("Goes subsonic at", sol.subsonicYd?.let { distText(it) } ?: "beyond this distance")
        InfoRow("Bullet path", inches(row.pathIn))
        InfoRow("Wind drift", inches(row.windDriftIn))
        if (shot.spinDrift) InfoRow("Spin drift", inches(row.spinDriftIn))
        if (shot.aeroJump) InfoRow("Aero jump", Num.fixed(milTo(eu, row.aeroJumpMil), 2) + " " + Adjust.unitLabel(eu))
        if (shot.coriolis) {
            InfoRow("Coriolis vertical", inches(row.coriolisVertIn))
            InfoRow("Coriolis horizontal", inches(row.coriolisHorizIn))
        }
        if (shot.cantDeg != 0.0) InfoRow("Cant", Num.trim(shot.cantDeg, 1) + "°")
    }
}

@Composable
private fun Chip(label: String, value: String, modifier: Modifier) {
    Card(modifier.fillMaxHeight().padding(horizontal = 4.dp), shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 15.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun BigCard(caption: String, value: String, unit: String, clicks: String, color: Color, modifier: Modifier) {
    Card(
        modifier.fillMaxHeight().padding(4.dp).clearAndSetSemantics { contentDescription = "$caption ${WindWords.direction(value)}$value $unit, $clicks clicks" },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(6.dp).background(color))
            Text(caption, fontSize = 15.sp, letterSpacing = 0.08.em, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
            Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.Bottom) {
                SettlingNumber(value, color, 40)
                Text(unit, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 6.dp, bottom = 7.dp))
            }
            Text(WindWords.direction(value) + "$clicks clicks", fontSize = 18.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 10.dp))
        }
    }
}

private class TableLine(val values: List<String>, val isTarget: Boolean, val band: SpeedBand)

private class TableData(
    val blocks: List<Pair<String, List<Pair<String, String>>>>,
    val heads: List<String>,
    val rows: List<TableLine>,
    val bands: Set<SpeedBand>,
    val text: String,
)

private fun buildTable(sol: Solution, r: Rifle, l: Load, b: Bullet, shot: ShotInputs, st: AppSettings): TableData {
    val pm = st.usePlusMinus; val prec = st.outputPrecision
    val lenU = Units.label(Quantity.LENGTH, st)
    val metricLen = Units.metric(Quantity.LENGTH, st)
    val text = StringBuilder()
    val atmo = shot.atmosphere
    val blocks = listOf(
        "Firearm: ${r.name}" to listOf(
            "Twist" to "1:${Num.trim(r.twistIn, 2)}in ${if (r.twistDirection.name == "LEFT") "L" else "R"}",
            "Sight height" to Num.trim(Units.toDisplay(Quantity.LENGTH, r.sightHeightIn, st), 2) + " $lenU",
            "Sight offset" to Num.trim(Units.toDisplay(Quantity.LENGTH, r.sightOffsetIn, st), 2) + " $lenU",
            "CF (elev/wind)" to "${Num.trim(r.elevationCorrection, 3)}/${Num.trim(r.windageCorrection, 3)}",
        ),
        "Ammo: ${l.name}" to listOf(
            "Bullet" to "${Num.trim(b.weightGr, 1)}gr ${Num.trim(b.diameterIn, 3)}\"",
            "Drag" to dragLabel(l, b, shot, st),
            "Muzzle vel" to velText(sol.muzzleVelocityFps),
            "Zero range" to distText(l.zeroRangeYd),
        ),
        "Atmosphere" to listOf(
            "Altitude" to Num.trim(Units.toDisplay(Quantity.ALTITUDE, atmo.altitudeFt, st), 0) + " " + Units.label(Quantity.ALTITUDE, st),
            "Temperature" to Num.trim(Units.toDisplay(Quantity.TEMPERATURE, atmo.temperatureF, st), 1) + Units.label(Quantity.TEMPERATURE, st),
            "Pressure" to Num.trim(Units.toDisplay(Quantity.PRESSURE, atmo.pressureInHg, st), 2) + " " + Units.label(Quantity.PRESSURE, st) +
                if (atmo.pressureIsAbsolute) " abs" else "",
            "Humidity" to Num.trim(atmo.humidityPct, 0) + "%",
        ) + (shot.ammoTempF?.let { listOf("Ammo temp" to AmmoTempText.temp(it, st)) } ?: emptyList()),
        "Shot data" to (listOf(
            "Distance" to distText(shot.distanceYd),
            "Look angle" to Num.trim(shot.lookAngleDeg, 1) + "°",
            "Wind" to speedText(shot.windSpeed1Mph) + " @ " + Num.trim(shot.windAngleDeg, 0) + "°",
            "Target" to if (shot.targetSpeedMph == 0.0) "Stationary" else
                speedText(abs(shot.targetSpeedMph)) + if (shot.targetSpeedMph > 0) " R" else " L",
            "Spin drift" to if (shot.spinDrift) "On" else "Off",
            "Coriolis" to if (shot.coriolis) "On (lat ${Num.trim(shot.latitudeDeg, 1)}°, az ${Num.trim(shot.azimuthDeg, 0)}°)" else "Off",
        ) + (if (shot.localGravity) listOf(
            "Gravity" to "${Num.fixed(Engine.gravityFor(shot), 3)} m/s² (local, lat ${Num.trim(shot.latitudeDeg, 1)}°)",
        ) else emptyList())),
    )
    blocks.forEach { (title, pairs) ->
        text.append("== ").append(title).append(" ==\n")
        pairs.chunked(2).forEach { two ->
            two.forEach { (k, v) -> text.append(k).append(": ").append(v).append("   ") }
            text.append('\n')
        }
    }
    val eu = Adjust.unitLabel(r.elevationUnit); val wu = Adjust.unitLabel(r.windageUnit)
    val heads = listOf("Range\n(${Units.label(Quantity.DISTANCE, st)})", "Path\n($lenU)", "Path\n($eu)", "Drift\n($lenU)",
        "Drift\n($wu)", "Vel\n(${Units.label(Quantity.VELOCITY, st)})", "Energy\n(${Units.label(Quantity.ENERGY, st)})", "TOF\n(s)")
    text.append('\n').append(heads.joinToString("\t") { it.replace('\n', ' ') }).append('\n')
    var rows = sol.rows.filter { it.rangeYd > 0 }
    if (st.tableSortDescending) rows = rows.reversed()
    val bands = HashSet<SpeedBand>()
    val out = rows.map { row ->
        val isTarget = abs(row.rangeYd - shot.distanceYd) < 1e-6
        val isZero = abs(row.rangeYd - l.zeroRangeYd) < 1e-6
        val band = SpeedBand.of(row.mach)
        bands += band
        val values = listOf(
            (if (isZero) "• " else "") + Num.trim(Units.toDisplay(Quantity.DISTANCE, row.rangeYd, st), 0) +
                (if (band.tag.isEmpty()) "" else " " + band.tag),
            Num.fixed(Units.toDisplay(Quantity.LENGTH, row.pathIn, st), if (metricLen) 1 else 2),
            Adjust.text(Adjust.dial(row.comeUpMil, r.elevationUnit, r.elevationCorrection), Adjust.Axis.ELEVATION, prec, r.elevationClick, pm),
            Num.fixed(Units.toDisplay(Quantity.LENGTH, row.windageIn, st), if (metricLen) 1 else 2),
            Adjust.text(Adjust.dial(row.windageMil, r.windageUnit, r.windageCorrection), Adjust.Axis.WINDAGE, prec, r.windageClick, pm),
            Num.trim(Units.toDisplay(Quantity.VELOCITY, row.velocityFps, st), 0),
            Num.trim(Units.toDisplay(Quantity.ENERGY, row.energyFtLb, st), 0),
            Num.fixed(row.tofS, 2),
        )
        text.append(values.joinToString("\t")).append('\n')
        TableLine(values, isTarget, band)
    }
    if (SpeedBand.TRANSONIC in bands || SpeedBand.SUBSONIC in bands) text.append('\n').append(SpeedBand.LEGEND).append('\n')
    return TableData(blocks, heads, out, bands, text.toString())
}

private val COL_W = intArrayOf(78, 78, 74, 78, 74, 72, 80, 62)

@Composable
private fun TableTab(r: Rifle, l: Load, b: Bullet, shot: ShotInputs, st: AppSettings, onText: (String) -> Unit) {
    val result = remember(r, l, b, shot, st) {
        runCatching {
            val maxR = st.tableMaxYd.coerceIn(50.0, 5000.0)
            val stepR = st.tableStepYd.coerceIn(1.0, 1000.0).coerceAtLeast(maxR / MAX_TABLE_ROWS)
            val sol = Engine.solve(r, l, b, shot, maxRangeYd = maxR, stepYd = stepR, extraRangesYd = listOf(shot.distanceYd, l.zeroRangeYd))
            buildTable(sol, r, l, b, shot, st)
        }
    }
    LaunchedEffect(result) {
        result.onSuccess { onText(it.text) }
            .onFailure { e -> onText(""); AppState.alert("Can't calculate", e.message ?: e.toString()) }
    }
    val t = result.getOrNull() ?: return
    val totalW = COL_W.sum()
    val headBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val stripe = MaterialTheme.colorScheme.surfaceContainer
    val hilite = MaterialTheme.colorScheme.primaryContainer
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val transonic = if (dark) Color(0xFF5A4A08) else Color(0xFFFFE9A8)
    val subsonic = if (dark) Color(0xFF6A2228) else Color(0xFFFFC9C9)
    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Column(Modifier.width(totalW.dp)) {
            t.blocks.forEach { (title, pairs) ->
                Text(title.uppercase(), Modifier.fillMaxWidth().background(headBg).padding(vertical = 4.dp), textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold, fontSize = 15.sp)
                pairs.chunked(2).forEach { two ->
                    Row {
                        two.forEach { (k, v) ->
                            Cell(k, totalW / 4, bold = true, start = true)
                            Cell(v, totalW / 4, start = true)
                        }
                    }
                }
            }
            Row(Modifier.background(headBg).height(IntrinsicSize.Min)) { t.heads.forEachIndexed { i, h -> Cell(h, COL_W[i], bold = true) } }
            t.rows.forEachIndexed { idx, line ->
                val bg = when {
                    line.isTarget -> hilite
                    line.band == SpeedBand.SUBSONIC -> subsonic
                    line.band == SpeedBand.TRANSONIC -> transonic
                    idx % 2 == 1 -> stripe
                    else -> Color.Transparent
                }
                Row(Modifier.background(bg).height(IntrinsicSize.Min)) { line.values.forEachIndexed { i, v -> Cell(v, COL_W[i], bold = line.isTarget) } }
            }
        }
    }
    if (SpeedBand.TRANSONIC in t.bands) BandKey("T", "Transonic: Mach 1.2 to 1.0. Accuracy starts to suffer", transonic)
    if (SpeedBand.SUBSONIC in t.bands) BandKey("S", "Subsonic: below Mach 1.0", subsonic)
}

@Composable
private fun BandKey(tag: String, label: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(34.dp).height(26.dp).background(color), contentAlignment = Alignment.Center) {
            Text(tag, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, Modifier.padding(start = 10.dp), fontSize = 15.sp)
    }
}

@Composable
private fun Cell(t: String, wDp: Int, bold: Boolean = false, start: Boolean = false) {
    Box(Modifier.width(wDp.dp).fillMaxHeight().padding(horizontal = 4.dp, vertical = 5.dp),
        contentAlignment = if (start) Alignment.CenterStart else Alignment.Center) {
        Text(t, fontSize = 15.sp, fontWeight = if (bold) FontWeight.Bold else null, textAlign = if (start) TextAlign.Start else TextAlign.Center,
            lineHeight = 19.sp)
    }
}
