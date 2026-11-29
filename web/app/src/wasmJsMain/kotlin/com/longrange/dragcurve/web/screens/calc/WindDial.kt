package com.longrange.dragcurve.web.screens.calc

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.ui.calc.WindText
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.sky
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun WindDial(angleDeg: Double, onPick: (Double) -> Unit, onRelease: () -> Unit, modifier: Modifier = Modifier) {
    var shownDeg by remember { mutableStateOf(WindText.normalize(angleDeg)) }
    var dragging by remember { mutableStateOf(false) }
    var value by remember { mutableStateOf(WindText.normalize(angleDeg)) }
    val scope = rememberCoroutineScope()
    val pick by rememberUpdatedState(onPick)
    val release by rememberUpdatedState(onRelease)
    LaunchedEffect(angleDeg) {
        value = WindText.normalize(angleDeg)
        if (!dragging) shownDeg = value
    }

    val face = MaterialTheme.colorScheme.surfaceContainerLowest
    val ink = MaterialTheme.colorScheme.onSurface
    val tickColor = MaterialTheme.colorScheme.outline
    val arrowColor = sky.accent
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val numSizePx = with(density) { min(15.sp.toPx(), 22.dp.toPx()) }
    val numStyle = TextStyle(fontSize = with(density) { numSizePx.toSp() }, fontWeight = FontWeight.Bold, color = ink)

    Canvas(
        modifier
            .semantics { contentDescription = "Wind direction dial: from ${WindText.clock(value)}. Tap the dial to change." }
            .pointerInput(Unit) {
                val minR = 10.dp.toPx()
                fun handle(p: Offset) {
                    val dx = p.x - size.width / 2f; val dy = p.y - size.height / 2f
                    if (dx * dx + dy * dy < minR * minR) return
                    val deg = WindText.normalize(atan2(dx.toDouble(), -dy.toDouble()) * 180.0 / PI)
                    shownDeg = deg
                    val snapped = WindText.normalize(rint(deg / 15.0) * 15.0)
                    if (snapped != value) { value = snapped; pick(snapped) }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    dragging = true
                    handle(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) { c.consume(); break }
                        handle(c.position)
                        c.consume()
                    }
                    dragging = false
                    val from = shownDeg
                    val turn = shortestTurn(from, value)
                    if (turn == 0.0 || Browser.prefersReducedMotion) shownDeg = value
                    else scope.launch {
                        animate(0f, 1f, animationSpec = tween(140)) { f, _ ->
                            if (!dragging) shownDeg = if (f >= 1f) value else WindText.normalize(from + turn * f)
                        }
                    }
                    release()
                }
            },
    ) {
        val d = density.density
        val cx = size.width / 2f; val cy = size.height / 2f
        val r = min(cx, cy) - 3f * d
        drawCircle(face, r, Offset(cx, cy))
        drawCircle(ink, r, Offset(cx, cy), style = Stroke(2.5f * d))
        for (h in 0 until 12) {
            val a = h * 30.0 * PI / 180.0
            val sx = sin(a).toFloat(); val sy = -cos(a).toFloat()
            if (h % 3 == 0) {
                val label = if (h == 0) "12" else h.toString()
                val rr = r - numSizePx * 0.95f
                val layout = measurer.measure(label, numStyle)
                drawText(layout, topLeft = Offset(cx + sx * rr - layout.size.width / 2f, cy + sy * rr - layout.size.height / 2f))
            } else {
                drawLine(tickColor, Offset(cx + sx * (r - 9f * d), cy + sy * (r - 9f * d)), Offset(cx + sx * (r - 2f * d), cy + sy * (r - 2f * d)), 2f * d)
            }
        }
        drawCircle(ink, 5f * d, Offset(cx, cy))
        val a = shownDeg * PI / 180.0
        val ux = sin(a).toFloat(); val uy = -cos(a).toFloat()
        val px = -uy; val py = ux
        val tail = r - numSizePx * 1.9f
        val tip = 11f * d
        val headLen = 16f * d; val headW = 11f * d; val shaftW = 4.5f * d
        val path = Path().apply {
            moveTo(cx + ux * tip, cy + uy * tip)
            lineTo(cx + ux * (tip + headLen) + px * headW, cy + uy * (tip + headLen) + py * headW)
            lineTo(cx + ux * (tip + headLen) + px * shaftW, cy + uy * (tip + headLen) + py * shaftW)
            lineTo(cx + ux * tail + px * shaftW, cy + uy * tail + py * shaftW)
            lineTo(cx + ux * tail - px * shaftW, cy + uy * tail - py * shaftW)
            lineTo(cx + ux * (tip + headLen) - px * shaftW, cy + uy * (tip + headLen) - py * shaftW)
            lineTo(cx + ux * (tip + headLen) - px * headW, cy + uy * (tip + headLen) - py * headW)
            close()
        }
        drawPath(path, arrowColor)
        drawPath(path, ink, style = Stroke(2f * d, join = StrokeJoin.Round))
    }
}

@Composable
fun WindDirectionBlock(angleDeg: Double, onPick: (Double) -> Unit, onRelease: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Wind is coming from", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        WindDial(angleDeg, onPick, onRelease, Modifier.padding(top = 6.dp, bottom = 4.dp).size(176.dp))
        Text(WindWords.hour(angleDeg), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth())
        Text(WindWords.side(angleDeg), fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center,
            minLines = 1, modifier = Modifier.fillMaxWidth())
        Text("Tap or drag the dial. 12 = from the target", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}
