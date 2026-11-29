package com.longrange.dragcurve.web.screens.data

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.exchange.ImportResult
import com.longrange.dragcurve.exchange.LibraryIngest
import com.longrange.dragcurve.exchange.Part
import com.longrange.dragcurve.exchange.PartKind
import com.longrange.dragcurve.exchange.PartStatus
import com.longrange.dragcurve.exchange.Parts
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.BigButton
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Intake
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.OutlineButton
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.RowDivider
import com.longrange.dragcurve.web.ScreenFrame
import com.longrange.dragcurve.web.SwitchRow

private class PartsState(val importing: Boolean) {
    var file: ImportResult? = null
    var fileName = ""
    var several: LibraryIngest.Prepared? = null
    var error: String? = null
    var parts: List<Part> = emptyList()
    var picked by mutableStateOf(setOf<String>())
    var open by mutableStateOf(setOf<PartKind>())

    init {
        if (importing) {
            val pending = PendingParts.file
            if (pending != null) {
                file = pending; fileName = PendingParts.name
                PendingParts.file = null
            } else Intake.file?.let { f ->
                Intake.file = null
                try {
                    val p = LibraryIngest.prepare(f.bytes, f.name)
                    val one = p.items.singleOrNull()?.takeIf { p.skipped.isEmpty() }
                    if (one != null) { file = one.result; fileName = one.name } else several = p
                } catch (e: Exception) { error = e.message ?: e.toString() }
            }
            file?.let { parts = Parts.list(it.libs, AppState.store, it.kind) }
        } else {
            parts = Parts.list(Parts.everything(AppState.store))
        }
        if (importing) picked = parts.filter { it.status != PartStatus.SAME }.map { it.key }.toSet()
        open = PartKind.entries.filter { k -> parts.count { it.kind == k } <= 30 }.toSet()
    }
}

@Composable
fun PartsScreen(route: Route) {
    val importing = route.flag("import")
    val st = RouteState.of(route) { PartsState(importing) }
    val title = if (importing) "Import chosen parts" else "Export chosen parts"
    val picked = st.picked
    val n = picked.size

    if (st.parts.isEmpty()) {
        ScreenFrame(title, route) {
            when {
                st.error != null -> Note("Can't import this file: ${st.error}")
                st.several != null -> {
                    val p = st.several!!
                    Note("This is a .zip of ${p.items.size} files (${p.rifles} firearms, ${p.loads} ammo, ${p.bullets} bullets). Its files are imported whole.")
                    BigButton("Import all of it…") { AppState.back(); FileFlows.confirmImport(p) }
                }
                importing && st.file == null -> Note("No file to import. Choose one with Import files… on Backup & sync.")
                else -> Note(if (importing) "This file holds nothing that can be imported." else "There is nothing in Skyward to export yet.")
            }
            EndSpace()
        }
        return
    }

    ScreenFrame(title, route, scroll = false, bottom = {
        BigButton(if (importing) "Import $n chosen" else "Export $n chosen…", Modifier.padding(bottom = com.longrange.dragcurve.web.SafeArea.bottom), enabled = n > 0) {
            if (importing) confirmImport(st) else confirmExport(st)
        }
    }) {
        LazyColumn(Modifier.fillMaxWidth()) {
            item {
                Note(
                    if (importing) "From ${st.fileName}. Pick what to bring into Skyward. Only adds and updates: nothing here is deleted, " +
                        "and where both have a record the most recently edited copy is kept. Ammo brings its firearm and bullet along when they aren't here yet."
                    else "Pick what to put in the file. Ammo takes its firearm and bullet along, a target card its firearm and ammo, " +
                        "and round counts their firearm, so the file always imports cleanly. The file holds no deletions: importing it only adds and updates."
                )
                val byKind = PartKind.entries.mapNotNull { k -> st.parts.count { it.kind == k && it.key in picked }.takeIf { it > 0 }?.let { "$it ${k.label.lowercase()}" } }
                Note(if (n == 0) "Nothing chosen yet." else "Chosen: " + byKind.joinToString(", ") + ".")
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    OutlineButton("Select all", Modifier.weight(1f)) { st.picked = st.parts.map { it.key }.toSet() }
                    OutlineButton("Select none", Modifier.weight(1f)) { st.picked = emptySet() }
                }
            }
            for (kind in PartKind.entries) {
                val list = st.parts.filter { it.kind == kind }
                if (list.isEmpty()) continue
                val isOpen = kind in st.open
                item(key = "head-${kind.name}") {
                    LazyCard(top = true, bottom = !isOpen) {
                        Row(Modifier.fillMaxWidth().clickable { st.open = if (isOpen) st.open - kind else st.open + kind }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(kind.label, style = MaterialTheme.typography.titleMedium)
                                if (!isOpen) Text("${list.count { it.key in picked }} of ${list.size} chosen", style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("›", fontSize = 26.sp, modifier = Modifier.rotate(if (isOpen) 270f else 90f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (isOpen) {
                    item(key = "all-${kind.name}") {
                        LazyCard {
                            RowDivider()
                            SwitchRow("All ${kind.label.lowercase()}", list.all { it.key in picked }, { on ->
                                st.picked = if (on) st.picked + list.map { it.key } else st.picked - list.map { it.key }.toSet()
                            }, first = true, sub = "${list.size}")
                        }
                    }
                    items(list, key = { it.key }) { p ->
                        LazyCard(bottom = p === list.last()) {
                            val sub = listOfNotNull(p.summary.ifBlank { null }, p.status?.label).joinToString(" · ")
                            SwitchRow(p.title, p.key in picked, { on -> st.picked = if (on) st.picked + p.key else st.picked - p.key }, sub = sub.ifBlank { null })
                        }
                    }
                }
                item(key = "gap-${kind.name}") { androidx.compose.foundation.layout.Spacer(Modifier.padding(4.dp)) }
            }
            item { EndSpace() }
        }
    }
}

@Composable
internal fun LazyCard(top: Boolean = false, bottom: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val r = 18.dp
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = if (top) r else 0.dp, topEnd = if (top) r else 0.dp, bottomStart = if (bottom) r else 0.dp, bottomEnd = if (bottom) r else 0.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)
        .background(MaterialTheme.colorScheme.surfaceContainerLowest, shape), content = content)
}

private fun alongText(extra: List<Part>): String {
    if (extra.isEmpty()) return ""
    val names = extra.take(8).joinToString(", ") { "${it.title} (${singular(it.kind)})" } + if (extra.size > 8) " and ${extra.size - 8} more" else ""
    return "\n\nAlso included because chosen items need them: $names."
}

private fun singular(k: PartKind) = when (k) {
    PartKind.FIREARM -> "firearm"; PartKind.AMMO -> "ammo"; PartKind.BULLET -> "bullet"; PartKind.LIBRARY -> "library bullet"
    PartKind.CARD -> "target card"; PartKind.ROUNDS -> "round counts"
}

private fun confirmExport(st: PartsState) {
    val store = AppState.store
    val sel = Parts.select(Parts.everything(store), st.picked)
    val extra = alongText(sel.broughtAlong)
    if (extra.isEmpty()) { startExport(st); return }
    AppState.confirm("Export ${st.picked.size} chosen?", extra.trim(), "Export…") { startExport(st) }
}

private fun startExport(st: PartsState) {
    val text = try { Parts.exportText(AppState.store, st.picked) } catch (e: Exception) { AppState.alert("Export failed", e.message ?: e.toString()); return }
    val name = "skyward-parts-${dayStamp()}.json"
    Browser.saveText(name, text) { r -> reportSave(r, name) }
}

private fun confirmImport(st: PartsState) {
    val f = st.file ?: return
    val store = AppState.store
    val keys = st.picked
    val sel = Parts.select(f.libs, keys, store, f.rifleNameHints)
    val newer = st.parts.count { it.key in keys && it.status == PartStatus.NEWER_HERE }
    AppState.confirm("Import ${keys.size} chosen?", "Nothing in Skyward is deleted. A copy of your data is kept first, so this can be undone from Earlier copies." +
        (if (newer > 0) "\n\n$newer chosen item(s) are newer here and will be kept as they are." else "") + alongText(sel.broughtAlong), "Import") {
        AppState.busy("Importing…") {
            try {
                val rep = Parts.import(store, f, keys)
                AppState.changed()
                AppState.back()
                AppState.alert("Import finished", ReportText.long(rep))
            } catch (e: Exception) {
                AppState.changed()
                AppState.alert("Import failed", e.message ?: e.toString())
            }
        }
    }
}
