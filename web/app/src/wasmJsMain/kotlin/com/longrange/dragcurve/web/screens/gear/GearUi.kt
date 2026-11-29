package com.longrange.dragcurve.web.screens.gear

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.engine.DragTables
import com.longrange.dragcurve.model.AppSettings
import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.CdPoint
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.Units
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.Icons
import com.longrange.dragcurve.web.SafeArea
import com.longrange.dragcurve.web.SkywardWordmark
import com.longrange.dragcurve.web.sky

@Composable
fun GearFrame(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = { AppState.back() },
    actions: @Composable RowScope.() -> Unit = {},
    showLogo: Boolean = false,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(sky.toolbar).padding(top = SafeArea.top).heightIn(min = 60.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null && AppState.stack.size > 1) IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) {
                Icon(Icons.back, contentDescription = null, tint = sky.onToolbar)
            } else Spacer(Modifier.width(12.dp))
            if (showLogo) SkywardWordmark(Modifier.weight(1f))
            else Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(title, color = sky.onToolbar, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) Text(subtitle, color = sky.onToolbar.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            CompositionLocalProvider(LocalContentColor provides sky.onToolbar) { actions() }
        }
        val body = Modifier.weight(1f).fillMaxWidth().imePadding()
        if (scroll) Column(body.verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().widthIn(max = 720.dp).align(Alignment.CenterHorizontally)) { content() }
        } else Column(body) { content() }
    }
}

fun leaveEditor(dirty: Boolean) {
    if (!dirty) { AppState.back(); return }
    AppState.show(Dialog.Confirm("Leave without saving?", "", yes = "Leave without saving", no = "Keep editing", danger = true) { AppState.back() })
}

@Composable
fun BrowseAction(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = "Browse database" }) {
        Icon(Icons.search, contentDescription = null, tint = sky.onToolbar, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        Text("Browse", color = sky.onToolbar, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun ToolbarMenu(items: List<Pair<String, () -> Unit>>) {
    if (items.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = "More options" }) {
            Icon(Icons.moreVert, contentDescription = null, tint = sky.onToolbar)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { (label, act) ->
                DropdownMenuItem(text = { Text(label, style = MaterialTheme.typography.bodyLarge) }, onClick = { open = false; act() })
            }
        }
    }
}

@Composable
fun Badge(text: String, color: Color) {
    Box(Modifier.padding(start = 8.dp).background(color, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun tagColor(tag: String): Color = if (tag == "Empirical") sky.empirical else MaterialTheme.colorScheme.secondary

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProfileRow(
    title: String, sub: String, tag: String? = null, selected: Boolean = false, big: Boolean = true, indent: Dp = 0.dp,
    menu: List<Pair<String, () -> Unit>> = emptyList(), onClick: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp)
            .combinedClickable(onClick = onClick, onLongClick = if (menu.isNotEmpty()) ({ open = true }) else null)
            .padding(start = 16.dp + indent, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).alpha(if (selected) 1f else 0f).semantics { if (selected) contentDescription = "On the Calculator" }) {
            Icon(Icons.check, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(end = if (menu.isEmpty()) 16.dp else 0.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false), style = TextStyle(fontSize = if (big) 20.sp else 18.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp),
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (tag != null) Badge(tag, tagColor(tag))
            }
            if (sub.isNotEmpty()) Text(sub, Modifier.padding(top = 2.dp), fontSize = 16.sp, lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        if (menu.isNotEmpty()) Box {
            IconButton(onClick = { open = true }, modifier = Modifier.size(56.dp).semantics { contentDescription = "More for $title" }) {
                Icon(Icons.moreVert, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                menu.forEach { (label, act) ->
                    DropdownMenuItem(text = { Text(label, style = MaterialTheme.typography.bodyLarge) }, onClick = { open = false; act() })
                }
            }
        }
    }
}

@Composable
fun TextLink(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(label, modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        fontSize = 17.sp, color = MaterialTheme.colorScheme.secondary, textDecoration = TextDecoration.Underline, textAlign = TextAlign.Center)
}

@Composable
fun EmptyList(text: String, actionLabel: String? = null, action: (() -> Unit)? = null, linkLabel: String? = null, link: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null && action != null) {
            Spacer(Modifier.height(16.dp))
            com.longrange.dragcurve.web.BigButton(actionLabel, onClick = action)
        }
        if (linkLabel != null && link != null) TextLink(linkLabel, onClick = link)
    }
}

@Composable
fun BcRowsEditor(rows: SnapshotStateList<BcRow>, onChange: () -> Unit = {}) {
    val settings = AppState.settings
    val velU = Units.label(Quantity.VELOCITY, settings)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text("BC", Modifier.weight(1f), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Min Vel ($velU)", Modifier.weight(1.3f).padding(start = 8.dp), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(52.dp))
        }
        rows.forEach { r ->
            androidx.compose.runtime.key(r.id) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    var bcText by remember { mutableStateOf(r.bc?.let { Num.trim(it, 4) } ?: "") }
                    var velText by remember { mutableStateOf(r.minVelFps?.let { Num.trim(Units.toDisplay(Quantity.VELOCITY, it, settings), 0) } ?: "") }
                    OutlinedTextField(bcText, { t -> bcText = numeric(t); r.bc = Num.parse(bcText); onChange() }, Modifier.weight(1f),
                        placeholder = { Text("BC") }, singleLine = true, shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), textStyle = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(velText, { t ->
                        velText = numeric(t)
                        r.minVelFps = Num.parse(velText)?.let { v -> Units.fromDisplay(Quantity.VELOCITY, v, settings) }
                        onChange()
                    }, Modifier.weight(1.3f), placeholder = { Text("Min Vel ($velU)") }, singleLine = true, shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), textStyle = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { rows.remove(r); onChange() }, enabled = rows.size > 1,
                        modifier = Modifier.size(52.dp).semantics { contentDescription = "Remove row" }) {
                        Icon(Icons.delete, contentDescription = null, modifier = Modifier.alpha(0.6f))
                    }
                }
            }
        }
        TextButton(onClick = { rows.add(BcRow.of(null, null)); onChange() }) {
            Icon(Icons.add, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add BC row", style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun numeric(t: String) = t.filter { it.isDigit() || it == '.' || it == ',' }

fun bcRowsText(rows: List<BcPoint>, settings: AppSettings): String =
    rows.sortedByDescending { it.minVelFps }.joinToString("\n") {
        Num.fixed(it.bc, 3) + "   ≥ " + Num.trim(Units.toDisplay(Quantity.VELOCITY, it.minVelFps, settings), 0) + " " +
            Units.label(Quantity.VELOCITY, settings)
    }

@Composable
fun MultiInfoRow(label: String, value: String, first: Boolean = false) {
    com.longrange.dragcurve.web.CustomRow(first = first) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodyLarge)
            Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
        }
    }
}

@Composable
fun DragCurvePlot(curve: List<CdPoint>) {
    if (curve.size < 2) return
    val lineColor = MaterialTheme.colorScheme.primary
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontSize = 14.sp, color = axisColor)
    Canvas(Modifier.fillMaxWidth().height(200.dp).semantics { contentDescription = "Measured drag curve plot" }) {
        val pts = curve.sortedBy { it.mach }
        val m0 = pts.first().mach; val m1 = pts.last().mach
        val g7 = pts.map { DragTables.lookup(DragTables.G7, it.mach) }
        val cdMax = (pts.maxOf { it.cd }).coerceAtLeast(g7.maxOrNull() ?: 0.0) * 1.1
        val left = 46.dp.toPx(); val bottom = size.height - 26.dp.toPx()
        val right = size.width - 8.dp.toPx(); val top = 8.dp.toPx()
        fun x(m: Double) = (left + (m - m0) / (m1 - m0).coerceAtLeast(1e-6) * (right - left)).toFloat()
        fun y(cd: Double) = (bottom - cd / cdMax * (bottom - top)).toFloat()
        drawLine(axisColor, Offset(left, bottom), Offset(right, bottom), 1f)
        drawLine(axisColor, Offset(left, top), Offset(left, bottom), 1f)
        drawText(measurer, "Cd", Offset(4.dp.toPx(), top), style)
        drawText(measurer, Num.trim(cdMax, 2), Offset(4.dp.toPx(), top + 18.dp.toPx()), style)
        drawText(measurer, "Mach " + Num.trim(m0, 2), Offset(left, bottom + 4.dp.toPx()), style)
        val end = measurer.measure(Num.trim(m1, 2), style)
        drawText(end, topLeft = Offset(right - end.size.width, bottom + 4.dp.toPx()))
        val pr = Path(); val pl = Path()
        pts.forEachIndexed { i, p ->
            if (i == 0) { pl.moveTo(x(p.mach), y(p.cd)); pr.moveTo(x(p.mach), y(g7[i])) }
            else { pl.lineTo(x(p.mach), y(p.cd)); pr.lineTo(x(p.mach), y(g7[i])) }
        }
        drawPath(pr, axisColor, style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
        drawPath(pl, lineColor, style = Stroke(width = 2.dp.toPx()))
    }
}

fun curveCaption(curve: List<CdPoint>): String {
    val s = curve.sortedBy { it.mach }
    return "Measured Cd vs Mach (${s.size} points, Mach ${Num.trim(s.first().mach, 2)}–${Num.trim(s.last().mach, 2)}); dashed: G7 reference"
}

@Composable
fun DragCurveRows(curve: List<CdPoint>) {
    com.longrange.dragcurve.web.CustomRow(first = true) { DragCurvePlot(curve) }
    com.longrange.dragcurve.web.CustomRow {
        Text(curveCaption(curve), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f))
    }
}

class DialogField(val label: String, initial: String = "", val numeric: Boolean = false, val hint: String = "") {
    val text: MutableState<String> = mutableStateOf(initial)
    val value: String get() = text.value
}

fun fieldsDialog(
    title: String, message: String?, fields: List<DialogField>, ok: String = "OK",
    neutral: String? = null, onNeutral: () -> Unit = {},
    below: (@Composable ColumnScope.() -> Unit)? = null,
    onOk: () -> Unit,
) {
    lateinit var d: Dialog.Custom
    d = Dialog.Custom {
        AlertDialog(
            onDismissRequest = { AppState.dismiss(d) },
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!message.isNullOrBlank()) Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    fields.forEach { f ->
                        OutlinedTextField(
                            value = f.text.value, onValueChange = { f.text.value = it }, label = { Text(f.label) },
                            placeholder = if (f.hint.isNotEmpty()) ({ Text(f.hint) }) else null,
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = if (f.numeric) KeyboardType.Number else KeyboardType.Text),
                        )
                    }
                    below?.invoke(this)
                }
            },
            confirmButton = { TextButton(onClick = { AppState.dismiss(d); onOk() }) { Text(ok) } },
            dismissButton = {
                Row {
                    if (neutral != null) TextButton(onClick = { AppState.dismiss(d); onNeutral() }) { Text(neutral) }
                    TextButton(onClick = { AppState.dismiss(d) }) { Text("Cancel") }
                }
            },
        )
    }
    AppState.show(d)
}

fun searchPickDialog(title: String, names: List<String>, onName: (String) -> Unit, onType: () -> Unit, onClear: (() -> Unit)?) {
    val query = mutableStateOf("")
    lateinit var d: Dialog.Custom
    d = Dialog.Custom {
        val words = query.value.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        val shown = names.filter { n -> n.lowercase().let { low -> words.all { low.contains(it) } } }
        AlertDialog(
            onDismissRequest = { AppState.dismiss(d) },
            title = { Text(title) },
            text = {
                Column {
                    OutlinedTextField(query.value, { query.value = it }, placeholder = { Text("Search ${names.size}…") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                    Column(Modifier.padding(top = 8.dp).heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                        shown.forEach { n ->
                            Text(n, Modifier.fillMaxWidth().clickable { AppState.dismiss(d); onName(n) }.padding(vertical = 10.dp, horizontal = 4.dp),
                                style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { AppState.dismiss(d); onType() }) { Text("Type it in…") } },
            dismissButton = {
                Row {
                    if (onClear != null) TextButton(onClick = { AppState.dismiss(d); onClear() }) { Text("Clear") }
                    TextButton(onClick = { AppState.dismiss(d) }) { Text("Cancel") }
                }
            },
        )
    }
    AppState.show(d)
}

@Composable
fun BigCount(text: String, description: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Text(text, Modifier.fillMaxWidth().semantics { contentDescription = description }, fontSize = 52.sp, fontWeight = FontWeight.Bold,
        lineHeight = 60.sp, color = color, textAlign = TextAlign.Center)
}

@Composable
fun CenterLine(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, bold: Boolean = false, modifier: Modifier = Modifier) {
    Text(text, modifier.fillMaxWidth(), fontSize = 15.sp, lineHeight = 21.sp, color = color, textAlign = TextAlign.Center,
        fontWeight = if (bold) FontWeight.Bold else null)
}
