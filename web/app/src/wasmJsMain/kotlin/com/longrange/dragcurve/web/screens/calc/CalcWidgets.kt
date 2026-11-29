package com.longrange.dragcurve.web.screens.calc

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.Units
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.RowDivider
import com.longrange.dragcurve.web.RowLabel

internal fun distText(yd: Double): String {
    val st = AppState.settings
    return Num.trim(Units.toDisplay(Quantity.DISTANCE, yd, st), 0) + " " + Units.label(Quantity.DISTANCE, st)
}

internal fun speedText(mph: Double): String {
    val st = AppState.settings
    return Num.trim(Units.toDisplay(Quantity.SPEED, mph, st), 1) + " " + Units.label(Quantity.SPEED, st)
}

internal fun velText(fps: Double): String {
    val st = AppState.settings
    return Num.trim(Units.toDisplay(Quantity.VELOCITY, fps, st), 0) + " " + Units.label(Quantity.VELOCITY, st)
}

@Composable
internal fun SegmentedRow(label: String, options: List<String>, selected: Int, first: Boolean = false, onPick: (Int) -> Unit) {
    if (!first) RowDivider()
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RowLabel(label, null)
        options.forEachIndexed { i, o ->
            val on = i == selected
            OutlinedButton(
                onClick = { onPick(i) }, shape = RoundedCornerShape(12.dp),
                border = BorderStroke(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    contentColor = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.padding(start = 6.dp).widthIn(min = 64.dp).semantics { this.selected = on; role = Role.RadioButton },
            ) { Text(o, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
internal fun ValueRow(label: String, value: String, color: Color? = null, sub: String? = null, first: Boolean = false) {
    if (!first) RowDivider()
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RowLabel(label, sub)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End,
            color = color ?: MaterialTheme.colorScheme.onSurface, modifier = Modifier.widthIn(max = 220.dp))
    }
}

@Composable
internal fun SettlingNumber(value: String, color: Color, sizeSp: Int) {
    AnimatedContent(value, transitionSpec = {
        if (Browser.prefersReducedMotion || initialState == "—") fadeIn(tween(0)) togetherWith fadeOut(tween(0))
        else {
            val up = (targetState.filter { it.isDigit() || it == '.' }.toDoubleOrNull() ?: 0.0) >=
                (initialState.filter { it.isDigit() || it == '.' }.toDoubleOrNull() ?: 0.0)
            (slideInVertically(tween(150)) { h -> if (up) h / 3 else -h / 3 } + fadeIn(tween(150))) togetherWith fadeOut(tween(90))
        }
    }) { v ->
        Text(v, color = color, fontSize = sizeSp.sp, fontWeight = FontWeight.Bold, maxLines = 1, lineHeight = (sizeSp + 4).sp)
    }
}

@Composable
internal fun ValueStepper(label: String, value: String, first: Boolean = false, onStep: (Int) -> Unit) {
    if (!first) RowDivider()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(label, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            com.longrange.dragcurve.web.StepButton("−", "Decrease $label") { onStep(-1) }
            Text(value, Modifier.weight(1f).padding(horizontal = 8.dp), textAlign = TextAlign.Center, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            com.longrange.dragcurve.web.StepButton("+", "Increase $label") { onStep(1) }
        }
    }
}

@Composable
internal fun HSpace(w: Int) = Spacer(Modifier.width(w.dp))
