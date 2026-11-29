package com.longrange.dragcurve.web.screens.calc

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.engine.Engine
import com.longrange.dragcurve.engine.Row as SolRow
import com.longrange.dragcurve.engine.clicks
import com.longrange.dragcurve.engine.milTo
import com.longrange.dragcurve.model.AppSettings
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.CardTarget
import com.longrange.dragcurve.model.Libraries
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.model.ShotInputs
import com.longrange.dragcurve.model.TargetCard
import com.longrange.dragcurve.ui.calc.Adjust
import com.longrange.dragcurve.ui.calc.DensityAltitude
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.Units
import com.longrange.dragcurve.ui.calc.WindText
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.BigButton
import com.longrange.dragcurve.web.ChoiceRow
import com.longrange.dragcurve.web.CustomRow
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.InfoRow
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.sky
import kotlin.math.abs

internal object CardShots {
    fun shotFor(t: CardTarget, base: ShotInputs): ShotInputs = base.copy(
        distanceYd = t.distanceYd,
        lookAngleDeg = t.lookAngleDeg,
        windSpeed1Mph = t.windSpeedMph ?: base.windSpeed1Mph,
        windSpeed2Mph = 0.0,
        windAngleDeg = t.windAngleDeg ?: base.windAngleDeg,
        targetSpeedMph = t.targetSpeedMph,
    )
}

internal class CardState {
    var selectedId by mutableStateOf<String?>(null)
    var shareText = ""

    fun cards(r: Rifle, l: Load): List<TargetCard> = AppState.store.targetCards(r.id, l.id).sortedBy { it.name.lowercase() }
    fun current(r: Rifle, l: Load): TargetCard? = cards(r, l).let { cs -> cs.firstOrNull { it.id == selectedId } ?: cs.firstOrNull() }

    fun newCard(r: Rifle, l: Load) {
        askName("New target card", "${l.name} card") { name ->
            val c = AppState.store.saveTargetCard(TargetCard(id = "", name = name, rifleId = r.id, loadId = l.id))
            selectedId = c.id
            AppState.changed()
        }
    }

    fun renameCard(r: Rifle, l: Load) {
        val c = current(r, l) ?: return
        askName("Rename card", c.name) { name -> AppState.store.saveTargetCard(c.copy(name = name)); AppState.changed() }
    }

    fun deleteCard(r: Rifle, l: Load) {
        val c = current(r, l) ?: return
        AppState.store.deleteTargetCard(c.id)
        selectedId = null
        AppState.changed()
        AppState.snack("Deleted \"${c.name}\"", "Undo") {
            AppState.store.restoreDeleted(Libraries(cards = listOf(c)))
            selectedId = c.id
            AppState.changed()
        }
    }

    private fun askName(title: String, initial: String, onOk: (String) -> Unit) {
        AppState.input(title, "Card name", initial, validate = { if (it.isBlank()) "Enter a name" else null }) { text ->
            text.trim().takeIf { it.isNotEmpty() }?.let(onOk)
        }
    }
}

private fun atmoText(shot: ShotInputs, st: AppSettings): String {
    val a = shot.atmosphere
    return Num.trim(Units.toDisplay(Quantity.TEMPERATURE, a.temperatureF, st), 0) + Units.label(Quantity.TEMPERATURE, st) + " · " +
        Num.trim(Units.toDisplay(Quantity.PRESSURE, a.pressureInHg, st), 2) + " " + Units.label(Quantity.PRESSURE, st) +
        " · DA " + Num.trim(Units.toDisplay(Quantity.ALTITUDE, DensityAltitude.of(a), st), 0) + " " + Units.label(Quantity.ALTITUDE, st)
}

private fun describe(t: CardTarget): String {
    val parts = mutableListOf(distText(t.distanceYd))
    if (t.lookAngleDeg != 0.0) parts += Num.trim(t.lookAngleDeg, 1) + "°"
    if (t.windSpeedMph != null || t.windAngleDeg != null)
        parts += "wind " + (t.windSpeedMph?.let { speedText(it) } ?: "current") + " @ " + (t.windAngleDeg?.let { Num.trim(it, 0) + "°" } ?: "current")
    if (t.targetSpeedMph != 0.0) parts += "moving " + speedText(abs(t.targetSpeedMph)) + if (t.targetSpeedMph > 0) " R" else " L"
    return parts.joinToString(" · ")
}

private class TargetAnswer(val elev: String, val wind: String)

@Composable
internal fun TargetCardPanel(state: CardState, r: Rifle, l: Load, b: Bullet, shot: ShotInputs) {
    val st = AppState.settings
    val rev = AppState.rev
    val cs = remember(rev, r.id, l.id) { state.cards(r, l) }
    val card = cs.firstOrNull { it.id == state.selectedId } ?: cs.firstOrNull()
    if (card == null) {
        state.shareText = ""
        Header("Target Card")
        Note("You have no target card for ${r.name} / ${l.name} yet.\n\nA target card is a list of your targets " +
            "(distance, slope, and optionally their own wind or movement). It shows the elevation and windage for every target at once, " +
            "using today's weather.")
        BigButton("Create target card", Modifier.padding(top = 10.dp)) { state.newCard(r, l) }
        return
    }
    if (state.selectedId != card.id) state.selectedId = card.id

    val answers: List<TargetAnswer?> = remember(card, r, l, b, shot, st) {
        val pm = st.usePlusMinus; val prec = st.outputPrecision
        val text = StringBuilder("${card.name}\n${r.name} / ${l.name}\n${atmoText(shot, st)}\n" +
            "Elevation ${Adjust.unitLabel(r.elevationUnit)}, windage ${Adjust.unitLabel(r.windageUnit)}\n\n")
        val list = card.targets.map { t ->
            val row: SolRow? = runCatching {
                val s = CardShots.shotFor(t, shot)
                Engine.solve(r, l, b, s, maxRangeYd = t.distanceYd, stepYd = t.distanceYd.coerceAtLeast(1.0)).at(t.distanceYd)
            }.getOrNull()
            if (row == null) null else {
                val e = Adjust.dial(row.comeUpMil, r.elevationUnit, r.elevationCorrection)
                val ec = clicks(row.comeUpMil, r.elevationUnit, r.elevationClick, r.elevationCorrection)
                val w = Adjust.dial(row.windageMil, r.windageUnit, r.windageCorrection)
                val wc = clicks(row.windageMil, r.windageUnit, r.windageClick, r.windageCorrection)
                val eText = Adjust.text(e, Adjust.Axis.ELEVATION, prec, r.elevationClick, pm)
                val wText = Adjust.text(w, Adjust.Axis.WINDAGE, prec, r.windageClick, pm)
                val lead = Adjust.text(milTo(r.windageUnit, row.leadMil), Adjust.Axis.WINDAGE, prec, r.windageClick, pm)
                var windLine = "$wText  (${Adjust.clicksText(wc, Adjust.Axis.WINDAGE, pm)})"
                if (t.targetSpeedMph != 0.0) windLine += "\nlead $lead"
                text.append(t.name.ifBlank { distText(t.distanceYd) }).append(" (").append(describe(t)).append("): ")
                    .append("elev ").append(eText).append(" / wind ").append(wText)
                if (t.targetSpeedMph != 0.0) text.append(" / lead ").append(lead)
                text.append('\n')
                TargetAnswer("$eText  (${Adjust.clicksText(ec, Adjust.Axis.ELEVATION, pm)})", windLine)
            }
        }
        state.shareText = text.toString()
        list
    }

    Header("Card")
    Group {
        if (cs.size > 1) ChoiceRow("Card", cs.map { it.name }, cs.indexOf(card), { i -> state.selectedId = cs[i].id }, first = true)
        else InfoRow("Card", card.name, first = true)
        InfoRow("Weather used", atmoText(shot, st))
    }
    val eu = Adjust.unitLabel(r.elevationUnit); val wu = Adjust.unitLabel(r.windageUnit)
    Header("Targets ($eu / $wu)")
    if (card.targets.isEmpty()) Note("This card has no targets yet. Tap \"Add target\" below. Tap a target later to change or delete it.")
    else Group {
        card.targets.forEachIndexed { i, t ->
            CustomRow(first = i == 0, padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                TargetRow(t, answers.getOrNull(i)) { editTarget(card, i) }
            }
        }
    }
    BigButton("Add target", Modifier.padding(top = 10.dp)) { editTarget(card, -1) }
    Note("Wind left blank on a target uses the main screen's wind (${speedText(shot.windSpeed1Mph)} @ ${Num.trim(shot.windAngleDeg, 0)}°).")
}

@Composable
private fun TargetRow(t: CardTarget, answer: TargetAnswer?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(t.name.ifBlank { distText(t.distanceYd) }, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(describe(t), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.End) {
            val mono = FontFamily.Monospace
            Text(answer?.elev ?: "—", color = sky.elevation, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = mono, textAlign = TextAlign.End)
            Text(answer?.wind ?: "—", color = sky.windage, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = mono, textAlign = TextAlign.End)
        }
    }
}

private fun editTarget(card: TargetCard, index: Int) {
    lateinit var d: Dialog
    d = Dialog.Custom { TargetDialog(card, index) { AppState.dismiss(d) } }
    AppState.show(d)
}

@Composable
private fun TargetDialog(card: TargetCard, index: Int, close: () -> Unit) {
    val st = AppState.settings
    val t = card.targets.getOrNull(index)
    fun disp(q: Quantity, v: Double?, dec: Int) = v?.let { Num.trim(Units.toDisplay(q, it, st), dec) } ?: ""
    var name by remember { mutableStateOf(t?.name ?: "") }
    var distance by remember { mutableStateOf(disp(Quantity.DISTANCE, t?.distanceYd, 0)) }
    var look by remember { mutableStateOf(t?.lookAngleDeg?.let { Num.trim(it, 1) } ?: "0") }
    var wind by remember { mutableStateOf(disp(Quantity.SPEED, t?.windSpeedMph, 1)) }
    var windAngle by remember { mutableStateOf(t?.windAngleDeg?.let { Num.trim(it, 0) } ?: "") }
    var moving by remember { mutableStateOf(disp(Quantity.SPEED, t?.targetSpeedMph, 1).ifEmpty { "0" }) }
    var distErr by remember { mutableStateOf<String?>(null) }
    var lookErr by remember { mutableStateOf<String?>(null) }

    fun save() {
        val dd = Num.parse(distance)?.let { Units.fromDisplay(Quantity.DISTANCE, it, st) }
        if (dd == null || dd <= 0 || dd > 5000) { distErr = "Enter a distance"; return }
        val la = Num.parse(look) ?: 0.0
        if (abs(la) >= 90) { lookErr = "Between −90 and 90"; return }
        val ws = Num.parse(wind)?.let { Units.fromDisplay(Quantity.SPEED, it, st) }?.takeIf { it >= 0 }
        val wa = Num.parse(windAngle)?.let { WindText.normalize(it) }
        val ts = Num.parse(moving)?.let { Units.fromDisplay(Quantity.SPEED, it, st) } ?: 0.0
        val nt = CardTarget(name = name.trim(), distanceYd = dd, lookAngleDeg = la, windSpeedMph = ws, windAngleDeg = wa, targetSpeedMph = ts)
        val list = card.targets.toMutableList()
        if (index in list.indices) list[index] = nt else list += nt
        AppState.store.saveTargetCard(card.copy(targets = list.sortedBy { it.distanceYd }))
        AppState.changed()
        close()
    }

    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (t == null) "Add target" else "Edit target") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DialogField("Name", name, { name = it }, text = true, placeholder = "e.g. Steel 1")
                DialogField("Distance (${Units.label(Quantity.DISTANCE, st)})", distance, { distance = it; distErr = null }, error = distErr)
                DialogField("Look angle (°)", look, { look = it; lookErr = null }, signed = true, helper = "+ uphill, − downhill", error = lookErr)
                DialogField("Wind speed (${Units.label(Quantity.SPEED, st)})", wind, { wind = it }, helper = "blank = current", placeholder = "current")
                DialogField("Wind angle (°)", windAngle, { windAngle = it }, helper = "blank = current", placeholder = "current")
                DialogField("Target speed (${Units.label(Quantity.SPEED, st)}, + right)", moving, { moving = it }, signed = true,
                    helper = "+ moving right, − moving left, 0 = stationary", last = true)
            }
        },
        confirmButton = { TextButton(onClick = { save() }) { Text("Save") } },
        dismissButton = {
            Row {
                if (t != null) TextButton(onClick = {
                    close()
                    AppState.confirm("Delete this target?", "\"${t.name.ifBlank { distText(t.distanceYd) }}\" will be removed from the card.",
                        "Delete", danger = true) {
                        AppState.store.saveTargetCard(card.copy(targets = card.targets.filterIndexed { i, _ -> i != index }))
                        AppState.changed()
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = close) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun DialogField(
    label: String, value: String, onChange: (String) -> Unit, text: Boolean = false, signed: Boolean = false,
    helper: String? = null, placeholder: String? = null, error: String? = null, last: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(if (text) v else v.filter { it.isDigit() || it == '.' || it == ',' || it == '-' }) },
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = true,
        isError = error != null,
        supportingText = (error ?: helper)?.let { { Text(it) } },
        trailingIcon = if (signed) ({
            TextButton(onClick = { val s = value.trim(); onChange(if (s.startsWith("-")) s.substring(1) else "-$s") }) { Text("+/−") }
        }) else null,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (text) KeyboardType.Text else KeyboardType.Decimal,
            capitalization = if (text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
