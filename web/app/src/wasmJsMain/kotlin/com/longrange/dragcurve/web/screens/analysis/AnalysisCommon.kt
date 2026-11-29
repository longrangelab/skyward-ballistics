package com.longrange.dragcurve.web.screens.analysis

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.analysis.HitSim
import com.longrange.dragcurve.analysis.TnfCompare
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.ProfileStore
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.Units
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.NumberField
import com.longrange.dragcurve.web.RowDivider
import com.longrange.dragcurve.web.RowLabel
import com.longrange.dragcurve.web.WebFs
import com.longrange.dragcurve.web.sky
import org.json.JSONObject

object UiPrefs {
    private const val DIR = "/data/ui"
    private const val PATH = "$DIR/analysis_ui.json"

    private val obj: JSONObject by lazy {
        runCatching { WebFs.read(PATH)?.decodeToString()?.let { JSONObject(it) } }.getOrNull() ?: JSONObject()
    }

    private fun save() {
        runCatching {
            WebFs.mkdirs(DIR)
            WebFs.write(PATH, obj.toString().encodeToByteArray())
        }
    }

    var rev by mutableStateOf(0)
        private set

    private fun changed() { save(); rev++ }

    val tnfEntries: List<TnfCompare.Entry> get() { rev; return TnfCompare.fromJson(obj.optString("tnfCompare", "").ifEmpty { null }) }
    fun setTnfEntries(e: List<TnfCompare.Entry>) { obj.put("tnfCompare", TnfCompare.toJson(e.take(TnfCompare.MAX_ENTRIES))); changed() }

    val tnfReference: Int get() { rev; return obj.optInt("tnfCompareRef", -1) }
    fun setTnf(e: List<TnfCompare.Entry>, ref: Int) {
        obj.put("tnfCompare", TnfCompare.toJson(e.take(TnfCompare.MAX_ENTRIES)))
        obj.put("tnfCompareRef", ref)
        changed()
    }

    val hitState: HitState get() { rev; return HitState.fromJson(obj.optString("hitSim", "").ifEmpty { null }) }
    fun setHitState(s: HitState) { obj.put("hitSim", s.toJson()); changed() }

    val TEXT_LABELS = listOf("Standard", "Large", "Extra large")
    val TEXT_SCALES = listOf(1f, 1.15f, 1.3f)

    val textScaleIndex: Int get() { rev; return obj.optInt("textScale", 0).coerceIn(0, TEXT_SCALES.lastIndex) }
    fun setTextScaleIndex(i: Int) { obj.put("textScale", i.coerceIn(0, TEXT_SCALES.lastIndex)); changed() }

    val textScale: Float get() = TEXT_SCALES[textScaleIndex]

    val reducedMotionChoice: Boolean get() { rev; return obj.optBoolean("reducedMotion", false) }
    fun setReducedMotion(on: Boolean) { obj.put("reducedMotion", on); changed() }

    val reducedMotion: Boolean get() = reducedMotionChoice || Browser.prefersReducedMotion

    val guideDone: Boolean get() { rev; return obj.optBoolean("guideDone", false) }
    fun setGuideDone() { if (!obj.optBoolean("guideDone", false)) { obj.put("guideDone", true); changed() } }
}

data class HitState(
    val useSaved: Boolean = true,
    val loadId: String? = null,
    val diameterIn: Double = 0.264,
    val weightGr: Double = 140.0,
    val bc: Double = 0.310,
    val g1: Boolean = false,
    val mvFps: Double = 2750.0,
    val sightHeightIn: Double = 1.75,
    val zeroYd: Double = 100.0,
    val twistIn: Double = 8.0,
    val inputs: HitSim.Inputs = HitSim.Inputs(),
) {
    fun toJson(): String = JSONObject().apply {
        put("useSaved", useSaved); loadId?.let { put("loadId", it) }
        put("diameterIn", diameterIn); put("weightGr", weightGr); put("bc", bc); put("g1", g1); put("mvFps", mvFps)
        put("sightHeightIn", sightHeightIn); put("zeroYd", zeroYd); put("twistIn", twistIn)
        val i = inputs
        put("rangeYd", i.rangeYd); put("targetWidthIn", i.targetWidthIn); put("targetHeightIn", i.targetHeightIn); put("round", i.round)
        put("windMph", i.windMph); put("windFromDeg", i.windFromDeg); put("mvSdFps", i.mvSdFps); put("bcSdPct", i.bcSdPct)
        put("rangeSdYd", i.rangeSdYd); put("windSpeedSdMph", i.windSpeedSdMph); put("windDirSdDeg", i.windDirSdDeg)
        put("groupMoa", i.groupMoa); put("aimSdMoa", i.aimSdMoa)
    }.toString()

    companion object {
        fun fromJson(text: String?): HitState {
            val d = HitState()
            if (text.isNullOrBlank()) return d
            return runCatching {
                val o = JSONObject(text)
                fun n(k: String, def: Double) = o.optDouble(k, def).takeIf { !it.isNaN() && !it.isInfinite() } ?: def
                val di = d.inputs
                HitState(
                    useSaved = o.optBoolean("useSaved", d.useSaved), loadId = o.optString("loadId").ifEmpty { null },
                    diameterIn = n("diameterIn", d.diameterIn), weightGr = n("weightGr", d.weightGr), bc = n("bc", d.bc),
                    g1 = o.optBoolean("g1", false), mvFps = n("mvFps", d.mvFps), sightHeightIn = n("sightHeightIn", d.sightHeightIn),
                    zeroYd = n("zeroYd", d.zeroYd), twistIn = n("twistIn", d.twistIn),
                    inputs = HitSim.Inputs(
                        rangeYd = n("rangeYd", di.rangeYd), targetWidthIn = n("targetWidthIn", di.targetWidthIn),
                        targetHeightIn = n("targetHeightIn", di.targetHeightIn), round = o.optBoolean("round", false),
                        windMph = n("windMph", di.windMph), windFromDeg = n("windFromDeg", di.windFromDeg),
                        mvSdFps = n("mvSdFps", di.mvSdFps), bcSdPct = n("bcSdPct", di.bcSdPct), rangeSdYd = n("rangeSdYd", di.rangeSdYd),
                        windSpeedSdMph = n("windSpeedSdMph", di.windSpeedSdMph), windDirSdDeg = n("windDirSdDeg", di.windDirSdDeg),
                        groupMoa = n("groupMoa", di.groupMoa), aimSdMoa = n("aimSdMoa", di.aimSdMoa),
                    ),
                )
            }.getOrDefault(d)
        }
    }
}

internal class Current(val rifle: Rifle?, val load: Load?, val bullet: Bullet?) {
    val complete get() = rifle != null && load != null && bullet != null

    companion object {
        fun resolve(store: ProfileStore): Current {
            val (rid, lid) = store.selection()
            val rifles = store.rifles()
            val rifle = rifles.firstOrNull { it.id == rid } ?: rifles.firstOrNull()
            val loads = rifle?.let { store.loads(it.id) }.orEmpty()
            val load = loads.firstOrNull { it.id == lid } ?: loads.firstOrNull()
            return Current(rifle, load, load?.let { store.bullet(it.bulletId) })
        }
    }
}

internal fun fmt(v: Double, dec: Int): String = Num.fixed(v, dec)

internal fun grouped(n: Int): String {
    val s = kotlin.math.abs(n).toString()
    val out = StringBuilder()
    s.forEachIndexed { i, c ->
        if (i > 0 && (s.length - i) % 3 == 0) out.append(',')
        out.append(c)
    }
    return (if (n < 0) "-" else "") + out
}

internal fun shown(q: Quantity, model: Double, dec: Int? = null): String {
    val s = AppState.settings
    val u = Units.label(q, s)
    val n = Num.trim(Units.toDisplay(q, model, s), dec ?: Units.decimals(q, s))
    return if (u.isEmpty()) n else if (u == "°") "$n°" else "$n $u"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SegmentedRow(label: String, options: List<String>, selected: Int, first: Boolean = false, onPick: (Int) -> Unit) {
    if (!first) RowDivider()
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RowLabel(label, null)
        SingleChoiceSegmentedButtonRow {
            options.forEachIndexed { i, o ->
                SegmentedButton(
                    selected = i == selected,
                    onClick = { if (i != selected) onPick(i) },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                    modifier = Modifier.widthIn(min = 64.dp),
                ) { Text(o, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
internal fun RangedRow(
    label: String, q: Quantity, value: Double, lo: Double, hi: Double, set: (Double) -> Unit,
    decimals: Int? = null, sub: String? = null, first: Boolean = false,
) {
    var error by remember { mutableStateOf<String?>(null) }
    val s = AppState.settings
    if (!first) RowDivider()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowLabel(label, sub)
            NumberField(q, value, { v ->
                val ok = v != null && v >= lo && v <= hi
                error = if (v == null || ok) null else {
                    val dec = decimals ?: Units.decimals(q, s)
                    val unit = Units.label(q, s).let { if (it.isEmpty() || it == "°") it else " $it" }
                    "Use ${Num.trim(Units.toDisplay(q, lo, s), dec)} to ${Num.trim(Units.toDisplay(q, hi, s), dec)}$unit"
                }
                if (ok) set(v!!)
            }, decimals = decimals, description = label)
            val unit = Units.label(q, s)
            if (unit.isNotEmpty()) Text(unit, Modifier.padding(start = 8.dp).widthIn(min = 28.dp), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        error?.let {
            Text(it, Modifier.fillMaxWidth().padding(top = 4.dp), color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
        }
    }
}

@Composable
internal fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val f = fraction.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(Color(0x22888888))) {
        if (f > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(f).widthIn(min = height).clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
internal fun HelpCard(title: String, body: String, buttons: List<Pair<String, () -> Unit>>, badge: String? = null, done: Boolean = false) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (badge != null) {
                    Box(
                        Modifier.padding(end = 12.dp).size(36.dp).clip(CircleShape).background(sky.accent)
                            .semantics { contentDescription = if (done) "Done" else "Step $badge" },
                        contentAlignment = Alignment.Center,
                    ) { if (done) androidx.compose.material3.Icon(com.longrange.dragcurve.web.Icons.check, contentDescription = "Done", tint = sky.onAccent) else Text(badge, color = sky.onAccent, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
                }
                Text(title, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
            Text(body, Modifier.padding(top = 8.dp, bottom = 4.dp), fontSize = 17.sp, lineHeight = 24.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            buttons.forEachIndexed { i, (label, go) ->
                Spacer(Modifier.height(6.dp))
                if (i == 0) Button(onClick = go, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label, textAlign = TextAlign.Center) }
                else OutlinedButton(onClick = go, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label, textAlign = TextAlign.Center) }
            }
        }
    }
}

@Composable
internal fun ButtonPair(left: String, onLeft: () -> Unit, right: String, onRight: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onLeft, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(left) }
        Button(onClick = onRight, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(right) }
    }
}

internal enum class Protection { PROTECTED, NOT_PROTECTED, UNKNOWN }

internal object StorageStatus {
    var persisted by mutableStateOf<Boolean?>(null)
        private set
    private var asked = false

    fun check() {
        if (asked) return
        asked = true
        runCatching { Browser.persisted { persisted = it } }
    }

    val protection: Protection get() = when {
        Browser.standalone || persisted == true -> Protection.PROTECTED
        persisted == false -> Protection.NOT_PROTECTED
        Browser.isIos -> Protection.NOT_PROTECTED
        else -> Protection.UNKNOWN
    }

    val label: String get() = when (protection) {
        Protection.PROTECTED -> "Protected"
        Protection.NOT_PROTECTED -> "Not protected"
        Protection.UNKNOWN -> "Can't tell"
    }

    val text: String get() = when (protection) {
        Protection.PROTECTED -> if (Browser.standalone) "Opened from the Home Screen: the browser keeps Skyward's data. Export a backup now and then all the same."
            else "This browser has promised to keep Skyward's data. Export a backup now and then all the same."
        Protection.NOT_PROTECTED -> if (Browser.isIos) "Safari may clear the data of websites you haven't opened for a few weeks. Add Skyward to the Home Screen (Share → Add to Home Screen) and export a backup now and then."
            else "This browser may clear the data when it runs short of space or the site isn't used for a while. Export a backup now and then (Backup & sync → Export everything)."
        Protection.UNKNOWN -> "This browser doesn't say whether it will keep the data. Export a backup now and then (Backup & sync → Export everything)."
    }
}

internal const val INSTALL_TITLE = "Install on iPhone"
internal const val INSTALL_TEXT =
    "Open Skyward in Safari, tap Share, then Add to Home Screen. From then on open it from the Home Screen: it works like an app, also offline at the range.\n\n" +
        "Your data stays in this browser on this device; nothing is sent to any server. Safari may clear the data of websites that are not on the Home Screen " +
        "after a few weeks unused, so add Skyward to the Home Screen, and export a backup now and then (Backup & sync → Export everything)."

@Composable
internal fun PickRow(label: String, options: List<String>, selected: Int, first: Boolean = false, sub: String? = null, enabled: Boolean = true,
                     onPick: (Int) -> Unit) = com.longrange.dragcurve.web.ChoiceRow(label, options, selected, onPick, first, sub, enabled)

@Composable
internal fun ToggleRow(label: String, checked: Boolean, first: Boolean = false, sub: String? = null, enabled: Boolean = true,
                       onChange: (Boolean) -> Unit) = com.longrange.dragcurve.web.SwitchRow(label, checked, onChange, first, sub, enabled)
