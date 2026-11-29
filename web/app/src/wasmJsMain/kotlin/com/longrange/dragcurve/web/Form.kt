package com.longrange.dragcurve.web

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.Units

@Composable
fun Header(title: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 22.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
        if (actionLabel != null && action != null) TextButton(onClick = action) { Text(actionLabel) }
    }
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
fun RowDivider() = HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
fun RowScope.RowLabel(label: String, sub: String?, bold: Boolean = false, modifier: Modifier = Modifier.weight(1f)) {
    Column(modifier.padding(end = 8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = if (bold) FontWeight.SemiBold else null)
        if (!sub.isNullOrBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FormRow(first: Boolean, onClick: (() -> Unit)? = null, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    if (!first) RowDivider()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .let { if (onClick != null && enabled) it.clickable(onClick = onClick) else it }
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

fun numberText(q: Quantity, model: Double?, decimals: Int? = null): String {
    val s = AppState.settings
    return model?.let { Num.trim(Units.toDisplay(q, it, s), decimals ?: Units.decimals(q, s)) } ?: ""
}

fun parseNumber(q: Quantity, text: String): Double? = Num.parse(text)?.let { Units.fromDisplay(q, it, AppState.settings) }

@Composable
fun NumberRow(
    label: String, q: Quantity, value: Double?, onChange: (Double?) -> Unit,
    first: Boolean = false, signed: Boolean = false, decimals: Int? = null, hint: String = "", sub: String? = null,
    action: Pair<String, () -> Unit>? = null, enabled: Boolean = true, fieldWidth: Dp = 120.dp,
) {
    if (!first) RowDivider()
    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowLabel(label, sub)
            NumberField(q, value, onChange, signed = signed, decimals = decimals, hint = hint, enabled = enabled, width = fieldWidth,
                description = label)
            val unit = Units.label(q, AppState.settings)
            if (unit.isNotEmpty()) Text(unit, Modifier.padding(start = 8.dp).widthIn(min = 28.dp), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (action != null) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
            Pill(action.first, enabled = enabled, onClick = action.second)
        }
    }
}

@Composable
fun NumberField(
    q: Quantity, value: Double?, onChange: (Double?) -> Unit, signed: Boolean = false, decimals: Int? = null,
    hint: String = "", enabled: Boolean = true, width: Dp = 120.dp, big: Boolean = false, description: String = "",
) {
    val settings = AppState.settings
    var text by remember { mutableStateOf(numberText(q, value, decimals)) }
    LaunchedEffect(value, settings) {
        val shown = parseNumber(q, text)
        val same = (shown == null && value == null) || (shown != null && value != null && numberText(q, shown, decimals) == numberText(q, value, decimals))
        if (!same) text = numberText(q, value, decimals)
    }
    val focus: FocusManager = LocalFocusManager.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (signed) {
            OutlinedButton(
                onClick = {
                    val t = text.trim()
                    text = if (t.startsWith("-")) t.substring(1) else if (t.isEmpty()) "-" else "-$t"
                    onChange(parseNumber(q, text))
                },
                enabled = enabled, contentPadding = PaddingValues(horizontal = 4.dp), modifier = Modifier.padding(end = 6.dp).width(56.dp).height(52.dp)
                    .semantics { contentDescription = "Change sign of $description" },
            ) { Text("+/−", fontSize = 18.sp) }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { t ->
                val clean = t.filter { it.isDigit() || it == '.' || it == ',' || it == '-' }
                text = clean
                onChange(parseNumber(q, clean))
            },
            enabled = enabled,
            singleLine = true,
            placeholder = if (hint.isNotEmpty()) ({ Text(hint) }) else null,
            textStyle = (if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge).copy(textAlign = TextAlign.End),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.width(width).semantics { if (description.isNotEmpty()) contentDescription = description },
            shape = RoundedCornerShape(12.dp),
        )
    }
}

@Composable
fun StepperRow(
    label: String, q: Quantity, value: Double?, onChange: (Double?) -> Unit, onStep: (Int) -> Unit,
    first: Boolean = false, decimals: Int? = null, sub: String? = null,
) {
    if (!first) RowDivider()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row { RowLabel(label, sub, bold = true) }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            StepButton("−", "Decrease $label") { onStep(-1) }
            Spacer(Modifier.width(12.dp))
            NumberField(q, value, onChange, decimals = decimals, width = 150.dp, big = true, description = label)
            val unit = Units.label(q, AppState.settings)
            if (unit.isNotEmpty()) Text(unit, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(12.dp))
            StepButton("+", "Increase $label") { onStep(1) }
        }
    }
}

@Composable
fun StepButton(glyph: String, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, shape = CircleShape, contentPadding = PaddingValues(0.dp),
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface),
        modifier = Modifier.size(60.dp).semantics { contentDescription = description },
    ) { Text(glyph, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
}

@Composable
fun TextRow(label: String?, value: String, onChange: (String) -> Unit, first: Boolean = false, hint: String = "", multiline: Boolean = false,
            enabled: Boolean = true) {
    if (!first) RowDivider()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (label != null) Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 6.dp))
        val focus = LocalFocusManager.current
        OutlinedTextField(
            value = value, onValueChange = onChange, enabled = enabled,
            singleLine = !multiline, minLines = if (multiline) 3 else 1,
            placeholder = if (hint.isNotEmpty()) ({ Text(hint) }) else null,
            keyboardOptions = KeyboardOptions(imeAction = if (multiline) ImeAction.Default else ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, first: Boolean = false, sub: String? = null, enabled: Boolean = true) {
    FormRow(first, onClick = { onChange(!checked) }, enabled = enabled) {
        RowLabel(label, sub)
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
fun ChoiceRow(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit, first: Boolean = false, sub: String? = null,
              enabled: Boolean = true) {
    FormRow(first, onClick = { AppState.choose(label, options, selected) { onPick(it) } }, enabled = enabled) {
        RowLabel(label, sub)
        Text(options.getOrNull(selected) ?: "—", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 200.dp))
        Chevron(down = true)
    }
}

@Composable
fun NavRow(label: String, value: String = "", first: Boolean = false, sub: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    FormRow(first, onClick = onClick, enabled = enabled) {
        RowLabel(label, sub)
        if (value.isNotEmpty()) Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
        Chevron(down = false)
    }
}

@Composable
fun InfoRow(label: String, value: String, first: Boolean = false, sub: String? = null) {
    FormRow(first) {
        RowLabel(label, sub)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 200.dp))
    }
}

@Composable
fun CustomRow(first: Boolean = false, padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp), content: @Composable ColumnScope.() -> Unit) {
    if (!first) RowDivider()
    Column(Modifier.fillMaxWidth().padding(padding), content = content)
}

@Composable
fun Chevron(down: Boolean) {
    Text("›", Modifier.padding(start = 6.dp).let { if (down) it.rotate(90f) else it }, fontSize = 26.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Foldable(title: String, summary: String, expanded: Boolean, onToggle: (Boolean) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Group {
        Row(
            Modifier.fillMaxWidth().clickable { onToggle(!expanded) }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (!expanded && summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", fontSize = 26.sp, modifier = Modifier.rotate(if (expanded) 270f else 90f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(expanded) { Column { content() } }
    }
}

@Composable
fun Pill(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(28.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).heightIn(min = 56.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

@Composable
fun OutlineButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(28.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).heightIn(min = 52.dp)) {
        Text(text, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
    }
}

@Composable
fun EndSpace() = Spacer(Modifier.height(32.dp))

@Composable
fun Tag(text: String, color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.padding(end = 6.dp)) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), color = color, style = MaterialTheme.typography.labelSmall)
    }
}
