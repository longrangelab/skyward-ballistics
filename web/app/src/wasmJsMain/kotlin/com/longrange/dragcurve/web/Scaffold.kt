package com.longrange.dragcurve.web

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun App() {
    SkywardTheme(dark = isDark(AppState.settings.theme), textScale = com.longrange.dragcurve.web.screens.analysis.UiPrefs.textScale) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                val route = AppState.top
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    for (r in AppState.stack) key(r) {
                        val isTop = r === route
                        Box(if (isTop) Modifier.fillMaxSize() else Modifier.clearAndSetSemantics {}.layout { m, c -> m.measure(c); layout(0, 0) {} }) {
                            ScreenContent(r)
                        }
                    }
                }
                if (route.id == ScreenId.CALCULATOR) InstallHint()
                if (route.id.tab != null) TabBar(AppState.tab)
            }
            SnackHost()
            AppState.dialogs.lastOrNull()?.let { DialogHost(it) }
        }
    }
}

private val TAB_ICONS: Map<Tab, ImageVector> = mapOf(
    Tab.CALCULATOR to Icons.target, Tab.GEAR to Icons.gear, Tab.ANALYSIS to Icons.analysis, Tab.MORE to Icons.more,
)

@Composable
private fun TabBar(current: Tab) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest, tonalElevation = 0.dp,
            modifier = Modifier.padding(bottom = SafeArea.bottom)) {
            Tab.entries.forEach { t ->
                NavigationBarItem(
                    selected = t == current,
                    onClick = { AppState.openTab(t) },
                    icon = { Icon(TAB_ICONS.getValue(t), contentDescription = null, modifier = Modifier.size(26.dp)) },
                    label = { Text(t.title, style = MaterialTheme.typography.labelMedium, fontWeight = if (t == current) FontWeight.Bold else null) },
                    colors = NavigationBarItemDefaults.colors(indicatorColor = sky.accent, selectedIconColor = sky.onAccent),
                )
            }
        }
    }
}

@Composable
fun ScreenFrame(
    title: String,
    route: Route? = null,
    actions: @Composable RowScope.() -> Unit = {},
    showLogo: Boolean = false,
    scroll: Boolean = true,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val canGoBack = route != null && route.id.tab == null && AppState.stack.size > 1
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(sky.toolbar).padding(top = SafeArea.top).heightIn(min = 60.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canGoBack) IconButton(onClick = { AppState.back() }, modifier = Modifier.semantics { contentDescription = "Back" }) {
                Icon(Icons.back, contentDescription = null, tint = sky.onToolbar)
            } else Spacer(Modifier.width(12.dp))
            if (showLogo) SkywardWordmark(Modifier.weight(1f))
            else Text(title, Modifier.weight(1f).padding(start = 4.dp), color = sky.onToolbar, style = MaterialTheme.typography.titleLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            CompositionToolbarActions(actions)
        }
        val body = Modifier.weight(1f).fillMaxWidth().imePadding()
        if (scroll) Column(body.verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().widthIn(max = 720.dp).align(Alignment.CenterHorizontally)) { content() }
        } else Column(body) { content() }
        if (bottom != null) Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest)) { bottom() }
    }
}

@Composable
private fun RowScope.CompositionToolbarActions(actions: @Composable RowScope.() -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides sky.onToolbar,
    ) { actions() }
}

@Composable
fun ToolbarIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = description }) {
        Icon(icon, contentDescription = null, tint = sky.onToolbar)
    }
}

@Composable
fun ToolbarText(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) { Text(text, color = sky.onToolbar, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun SkywardWordmark(modifier: Modifier = Modifier) {
    Row(modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.logo, contentDescription = null, tint = sky.onToolbar, modifier = Modifier.size(34.dp))
        Spacer(Modifier.width(8.dp))
        Text("SKYWARD", color = sky.onToolbar, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
    }
}

@Composable
private fun SnackHost() {
    val s = AppState.snack ?: return
    LaunchedEffect(s.id) {
        delay(if (s.long) 6000 else 3000)
        if (AppState.snack?.id == s.id) AppState.snack = null
    }
    Box(Modifier.fillMaxSize().padding(bottom = SafeArea.bottom + 84.dp, start = 12.dp, end = 12.dp), contentAlignment = Alignment.BottomCenter) {
        Snackbar(
            action = s.action?.let { a -> { TextButton(onClick = { AppState.snack = null; s.onAction?.invoke() }) { Text(a, color = sky.accent) } } },
            modifier = Modifier.widthIn(max = 600.dp),
        ) { Text(s.text, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun DialogHost(d: Dialog) {
    when (d) {
        is Dialog.Alert -> AlertDialog(
            onDismissRequest = { AppState.dismiss(d) },
            title = { Text(d.title) },
            text = { Box(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) { Text(d.text, style = MaterialTheme.typography.bodyLarge) } },
            confirmButton = { TextButton(onClick = { AppState.dismiss(d); d.onOk() }) { Text(d.ok) } },
        )
        is Dialog.Confirm -> AlertDialog(
            onDismissRequest = { AppState.dismiss(d); d.onNo() },
            title = { Text(d.title) },
            text = { Box(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) { Text(d.text, style = MaterialTheme.typography.bodyLarge) } },
            confirmButton = {
                TextButton(onClick = { AppState.dismiss(d); d.onYes() }) {
                    Text(d.yes, color = if (d.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                Row {
                    if (d.neutral != null) TextButton(onClick = { AppState.dismiss(d); d.onNeutral() }) { Text(d.neutral) }
                    TextButton(onClick = { AppState.dismiss(d); d.onNo() }) { Text(d.no) }
                }
            },
        )
        is Dialog.Choose -> AlertDialog(
            onDismissRequest = { AppState.dismiss(d) },
            title = { Text(d.title) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    d.options.forEachIndexed { i, o ->
                        Row(Modifier.fillMaxWidth().clickable { AppState.dismiss(d); d.onPick(i) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (d.selected >= 0) RadioButton(selected = i == d.selected, onClick = { AppState.dismiss(d); d.onPick(i) })
                            Column(Modifier.padding(start = if (d.selected >= 0) 4.dp else 8.dp)) {
                                Text(o, style = MaterialTheme.typography.bodyLarge)
                                d.subs.getOrNull(i)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { AppState.dismiss(d) }) { Text("Cancel") } },
        )
        is Dialog.Input -> {
            var text by remember(d) { mutableStateOf(d.initial) }
            val error = d.validate(text)
            AlertDialog(
                onDismissRequest = { AppState.dismiss(d) },
                title = { Text(d.title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        d.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        OutlinedTextField(
                            value = text, onValueChange = { text = it }, label = { Text(d.label) },
                            singleLine = !d.multiline, minLines = if (d.multiline) 3 else 1,
                            isError = error != null && text.isNotEmpty(),
                            supportingText = if (error != null && text.isNotEmpty()) ({ Text(error) }) else null,
                            keyboardOptions = KeyboardOptions(keyboardType = if (d.numeric) KeyboardType.Decimal else KeyboardType.Text),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { AppState.dismiss(d); d.onOk(text) }, enabled = error == null) { Text(d.ok) } },
                dismissButton = { TextButton(onClick = { AppState.dismiss(d) }) { Text("Cancel") } },
            )
        }
        is Dialog.Busy -> AlertDialog(
            onDismissRequest = {},
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(32.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(d.text, style = MaterialTheme.typography.bodyLarge)
                }
            },
            confirmButton = {},
        )
        is Dialog.Custom -> d.content()
    }
}

@Composable
private fun InstallHint() {
    val marker = remember { java.io.File("/data/web/install-hint-closed") }
    var closed by remember { mutableStateOf(!Browser.isIos || Browser.standalone || marker.exists()) }
    if (closed) return
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Put Skyward on your Home Screen", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text("Tap Share, then Add to Home Screen. It then opens like an app and works offline. " +
                    "Do it before entering your gear: the Home Screen app keeps its own data, separate from Safari.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            IconButton(onClick = {
                java.io.File("/data/web").mkdirs()
                marker.writeText("1")
                closed = true
            }, modifier = Modifier.semantics { contentDescription = "Close" }) {
                Icon(Icons.close, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

object SafeArea {
    var top = 0.dp
    var bottom = 0.dp
}
