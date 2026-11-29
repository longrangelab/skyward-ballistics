package com.longrange.dragcurve.web.screens.data

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.longrange.dragcurve.exchange.BrowseEntry
import com.longrange.dragcurve.exchange.BrowseKind
import com.longrange.dragcurve.exchange.BrowsePick
import com.longrange.dragcurve.exchange.BrowseStatus
import com.longrange.dragcurve.exchange.EmpiricalLink
import com.longrange.dragcurve.exchange.ProfileBrowser
import com.longrange.dragcurve.exchange.SharedIntake
import com.longrange.dragcurve.model.ImportReport
import com.longrange.dragcurve.model.ProfileSource
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.ui.calc.BulletSearch
import com.longrange.dragcurve.ui.calc.LoadFlags
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.Icons
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.SafeArea
import com.longrange.dragcurve.web.ScreenFrame
import com.longrange.dragcurve.web.ScreenId
import com.longrange.dragcurve.web.Tag
import com.longrange.dragcurve.web.ToolbarIcon
import com.longrange.dragcurve.web.nowMs
import com.longrange.dragcurve.web.sky

private class BrowserState(route: Route) {
    var kind by mutableStateOf(if (route.arg("kind") == "1") BrowseKind.FIREARM else BrowseKind.AMMO)
    val rifle: Rifle? = route.arg("rifle")?.let { id -> AppState.store.rifles().firstOrNull { it.id == id } }
    val sharedSource: String? = route.arg("shared")

    var all by mutableStateOf<List<BrowseEntry>>(emptyList())
    var sources by mutableStateOf<List<ProfileSource>>(emptyList())
    val texts = HashMap<String, String>()
    var errors by mutableStateOf<Map<String, String>>(emptyMap())
    var loading by mutableStateOf(true)
    var started = false

    var query by mutableStateOf("")
    var sourceFilter by mutableStateOf<String?>(null)
    var cartridgeFilter by mutableStateOf<String?>(null)
    var fitsOnly by mutableStateOf<Boolean?>(null)
    var putOn by mutableStateOf(rifle?.id ?: "")
    var ticks by mutableStateOf(setOf<String>())
    var bulletPicks by mutableStateOf(mapOf<String, String>())

    init {
        if (sharedSource != null) {
            putOn = ""; fitsOnly = false; sourceFilter = sharedSource
        }
    }

    fun load() {
        loading = true
        Browser.later(30) {
            val s = AppState.store
            val target = putOn.ifEmpty { null }
            val srcs = ProfileBrowser.sources(s)
            val entries = ArrayList<BrowseEntry>()
            val errs = LinkedHashMap<String, String>()
            texts.clear()
            val now = nowMs()
            for (src in srcs) {
                try {
                    val text = DataFiles.readSource(src)
                    entries += ProfileBrowser.readerFor(text).entries(src, text, s, target)
                    texts[src.id] = text
                    ProfileBrowser.markRead(s, src.id, now)
                } catch (e: Throwable) {
                    val why = DataFiles.explain(e)
                    errs[src.name] = why
                    ProfileBrowser.markRead(s, src.id, now, why)
                }
            }
            sources = srcs; all = entries; errors = errs
            val keys = entries.map { it.key }.toSet()
            ticks = ticks.filter { it in keys }.toSet()
            if (sourceFilter != null && srcs.none { it.id == sourceFilter }) sourceFilter = null
            val r0 = rifle
            if (fitsOnly == null) fitsOnly = kind == BrowseKind.AMMO && r0 != null && entries.any { it.kind == BrowseKind.AMMO && ProfileBrowser.fits(it, r0) }
            loading = false
        }
    }

    val shown: List<BrowseEntry>
        get() = ProfileBrowser.filter(all, ProfileBrowser.Filter(kind, query, sourceFilter, cartridgeFilter, if (fitsOnly == true) rifle else null))

    fun bulletLine(e: BrowseEntry): Pair<String, Boolean>? {
        val bm = e.bullet ?: return null
        val picked = bulletPicks[bm.epBulletId]
        return when {
            picked == EmpiricalLink.CREATE -> "Bullet: " + bm.fallbackLabel.replaceFirstChar { it.lowercase() } to bm.noBc
            picked != null -> "Bullet: " + (AppState.store.bullet(picked)?.let { BulletSearch.title(it) } ?: "your choice") + " (your choice)" to false
            bm.matched != null -> null
            bm.noBc -> "Check: " + bm.fallbackLabel to true
            else -> "Bullet: no sure match. " + bm.fallbackLabel + " unless you choose one" to true
        }
    }

    fun tick(key: String, on: Boolean) { ticks = if (on) ticks + key else ticks - key }
}

@Composable
fun ProfileBrowserScreen(route: Route) {
    val st = RouteState.of(route) { BrowserState(route) }
    LaunchedEffect(Unit) { if (!st.started) { st.started = true; st.load() } }
    val kind = st.kind
    val title = if (kind == BrowseKind.FIREARM) "Browse database: firearms" else "Browse database: ammo"
    val shown = st.shown
    val tickable = shown.filter { it.status != BrowseStatus.SAME }
    val allTicked = tickable.isNotEmpty() && tickable.all { it.key in st.ticks }
    val n = st.ticks.size

    ScreenFrame(title, route, scroll = false,
        actions = {
            ToolbarIcon(Icons.moreVert, "More options") {
                AppState.choose("Databases", listOf("Add a database…", "Manage databases", "Read the files again")) { i ->
                    when (i) {
                        0 -> addDatabase { st.load() }
                        1 -> AppState.open(ScreenId.LIBRARIES)
                        else -> st.load()
                    }
                }
            }
        },
        bottom = if (st.sources.isEmpty()) null else ({
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp + SafeArea.bottom),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val keys = tickable.map { it.key }
                    st.ticks = if (allTicked) st.ticks - keys.toSet() else st.ticks + keys
                }, enabled = tickable.isNotEmpty(), shape = RoundedCornerShape(28.dp), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Text(if (allTicked) "Untick all shown" else "Select all shown")
                }
                Button(onClick = { import(st) }, enabled = n > 0, shape = RoundedCornerShape(28.dp), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Text(if (n == 0) "Import" else "Import $n")
                }
            }
        }),
    ) {
        val focus = LocalFocusManager.current
        OutlinedTextField(
            value = st.query, onValueChange = { st.query = it }, singleLine = true,
            placeholder = { Text("Search") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), shape = RoundedCornerShape(12.dp),
        )
        Chips(st)
        val status = statusText(st, shown)
        if (status.isNotEmpty()) Text(status, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (shown.isEmpty() && !st.loading) EmptyBox(st)
        else LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(shown, key = { it.key }) { e -> EntryRow(st, e) }
        }
    }
}

private fun statusText(st: BrowserState, shown: List<BrowseEntry>): String {
    val kind = st.kind
    val all = st.all
    val listed = if (st.sourceFilter == null) ProfileBrowser.newestCopies(all) else all.filter { it.sourceId == st.sourceFilter }
    val total = listed.count { it.kind == kind }
    val hidden = if (st.sourceFilter == null) ProfileBrowser.hiddenCopies(all, kind) else 0
    val received = st.sharedSource?.let { id -> st.sources.firstOrNull { it.id == id } }?.takeIf { !st.loading }?.let { src ->
        val at = if (src.receivedAt == 0L) "" else Browser.localTime(src.receivedAt)
        SharedIntake.banner(SharedIntake.counts(all, src.id), at) + " Nothing changes until you tick and tap Import."
    }
    fun count(n: Int) = if (kind == BrowseKind.FIREARM) (if (n == 1) "1 firearm" else "$n firearms") else "$n ammo"
    val problems = st.errors.map { (name, why) -> "\"$name\": $why." }
    return (listOfNotNull(received) + problems + listOfNotNull(
        if (hidden > 0) "$hidden shown once: they are in more than one database, and the newest copy is listed." else null,
        when {
            st.loading -> "Reading the database…"
            st.sources.isEmpty() -> null
            shown.size == total -> count(total)
            else -> "${shown.size} of ${count(total)} shown"
        }
    )).joinToString("\n")
}

@Composable
private fun Chips(st: BrowserState) {
    val r0 = st.rifle
    val kind = st.kind
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable fun chip(text: String, checked: Boolean, onClick: () -> Unit) =
            FilterChip(selected = checked, onClick = onClick, label = { Text(text, style = MaterialTheme.typography.bodyLarge) }, modifier = Modifier.heightIn(min = 44.dp))
        chip("Ammo", kind == BrowseKind.AMMO) { switchKind(st, BrowseKind.AMMO) }
        chip("Firearms", kind == BrowseKind.FIREARM) { switchKind(st, BrowseKind.FIREARM) }
        if (kind == BrowseKind.AMMO && r0 != null) {
            chip("Fits ${r0.name}", st.fitsOnly == true) { st.fitsOnly = true }
            chip("All ammo", st.fitsOnly != true) { st.fitsOnly = false }
        }
        if (kind == BrowseKind.AMMO) {
            val rifles = AppState.store.rifles()
            val name = rifles.firstOrNull { it.id == st.putOn }?.name
            chip("Put on: " + (name ?: "the database's own firearm"), true) {
                AppState.choose("Put the ammo you import on", rifles.map { it.name } + listOf("The firearm the database has each one with")) { i ->
                    st.putOn = rifles.getOrNull(i)?.id ?: ""
                    st.ticks = emptySet()
                    st.load()
                }
            }
        }
        val carts = ProfileBrowser.cartridges(st.all, kind)
        if (carts.size > 1 || st.cartridgeFilter != null) {
            chip("Cartridge: " + (st.cartridgeFilter ?: "all"), st.cartridgeFilter != null) {
                AppState.choose("Cartridge", listOf("All cartridges") + carts) { i -> st.cartridgeFilter = if (i == 0) null else carts[i - 1] }
            }
        }
        if (st.sources.size > 1) {
            chip("Database: " + (st.sources.firstOrNull { it.id == st.sourceFilter }?.name ?: "all"), st.sourceFilter != null) {
                AppState.choose("Database", listOf("All databases") + st.sources.map { it.name }) { i -> st.sourceFilter = if (i == 0) null else st.sources[i - 1].id }
            }
        }
    }
}

private fun switchKind(st: BrowserState, k: BrowseKind) {
    if (st.kind != k) { st.kind = k; st.cartridgeFilter = null }
}

@Composable
private fun EmptyBox(st: BrowserState) {
    val what = if (st.kind == BrowseKind.FIREARM) "firearms" else "ammo"
    val listed = if (st.sourceFilter == null) ProfileBrowser.newestCopies(st.all) else st.all.filter { it.sourceId == st.sourceFilter }
    val total = listed.count { it.kind == st.kind }
    var text: String
    var action: Pair<String, () -> Unit>? = null
    when {
        st.sources.isEmpty() -> {
            text = "No database added yet.\n\nChoose your Empirical Precision backup file, or a Skyward Ballistics library or backup file, once. Skyward keeps a copy in this browser, " +
                "and its $what are listed here every time.\n\n$WEB_EP_HELP"
            action = "Add a database…" to { addDatabase { st.load() } }
        }
        total == 0 && st.errors.isNotEmpty() -> {
            text = "The database can't be opened. Add it again."
            action = "Add a database…" to { addDatabase { st.load() } }
        }
        total == 0 -> text = "The database has no $what."
        st.fitsOnly == true && st.query.isBlank() && st.cartridgeFilter == null -> {
            text = "Nothing in the database is for ${st.rifle?.name ?: "this firearm"}."
            action = "Show all ammo" to { st.fitsOnly = false }
        }
        else -> text = "Nothing matches. Try fewer words, or clear the filters."
    }
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        action?.let { (label, go) -> Button(onClick = go, modifier = Modifier.padding(top = 16.dp).heightIn(min = 52.dp), shape = RoundedCornerShape(28.dp)) { Text(label) } }
    }
}

@Composable
private fun EntryRow(st: BrowserState, e: BrowseEntry) {
    val ticked = e.key in st.ticks
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = ticked, onCheckedChange = { on -> st.tick(e.key, on) }, enabled = e.status != BrowseStatus.SAME)
            Column(Modifier.weight(1f).clickable { details(st, e) }.padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(e.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
                    val color = when (e.status) {
                        BrowseStatus.NEW -> sky.empirical
                        BrowseStatus.UPDATE -> sky.windage
                        BrowseStatus.SAME -> Color.Gray
                    }
                    Tag(e.status.label, color)
                }
                val sub = if (st.sources.size > 1) listOf(e.summary, e.sourceName).filter { it.isNotBlank() }.joinToString("\n") else e.summary
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val line = if (e.status == BrowseStatus.SAME) null else st.bulletLine(e)
                if (line != null) Text(line.first, style = MaterialTheme.typography.bodySmall,
                    color = if (line.second) sky.warn else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun details(st: BrowserState, e: BrowseEntry) {
    val lines = ArrayList<String>()
    lines += when (e.status) {
        BrowseStatus.NEW -> "New: not in Skyward Ballistics yet."
        BrowseStatus.UPDATE -> "Already here. Importing updates it from the database; your zero and other settings here are kept."
        BrowseStatus.SAME -> "Already here and the same. Nothing to import."
    }
    if (st.sources.size > 1) lines += "Database: ${e.sourceName}"
    st.bulletLine(e)?.let { lines += it.first }
    lines += ""
    e.details.forEach { (k, v) -> lines += "$k: $v" }
    val text = lines.joinToString("\n")
    if (e.status == BrowseStatus.SAME) { AppState.show(Dialog.Alert(e.title, text, ok = "Close")); return }
    val on = e.key in st.ticks
    val bm = e.bullet
    AppState.show(Dialog.Confirm(e.title, text, yes = if (on) "Untick" else "Tick to import", no = "Close",
        neutral = if (bm != null) "Choose bullet…" else null, onNeutral = { if (bm != null) chooseBullet(st, bm) }) { st.tick(e.key, !on) })
}

private fun chooseBullet(st: BrowserState, bm: EmpiricalLink.BulletMatch) {
    val cands = bm.candidates
    val labels = cands.map { BulletSearch.title(it) } + listOf("Pick another bullet…") + listOfNotNull(bm.createOption)
    val subs = cands.map { BulletSearch.subtitle(it) + if (it.source == "library") "" else " · mine" }
    AppState.choose("Bullet for ${bm.epName}", labels, subs = subs) { i ->
        when {
            i < cands.size -> st.bulletPicks = st.bulletPicks + (bm.epBulletId to cands[i].id)
            i == cands.size -> AppState.open(ScreenId.BULLET_LIBRARY, "pick" to "true") { id ->
                if (id != null) st.bulletPicks = st.bulletPicks + (bm.epBulletId to id)
            }
            else -> st.bulletPicks = st.bulletPicks + (bm.epBulletId to EmpiricalLink.CREATE)
        }
    }
}

private fun import(st: BrowserState) {
    val picked = st.all.filter { it.key in st.ticks }
    if (picked.isEmpty()) return
    val unclear = picked.filter { it.firearmAmbiguous }
    val rifles = AppState.store.rifles()
    if (st.putOn.isEmpty() && unclear.isNotEmpty() && rifles.isNotEmpty()) {
        AppState.choose(if (unclear.size == 1) "Which firearm is \"${unclear[0].title}\" for?" else "${unclear.size} of these fit several firearms in the database. Put them on:",
            rifles.map { it.name }) { i -> import(st, picked, rifles[i].id) }
        return
    }
    import(st, picked, null)
}

private fun import(st: BrowserState, picked: List<BrowseEntry>, ambiguousRifleId: String?) {
    val s = AppState.store
    val bySource = picked.groupBy { it.sourceId }
    val picks = st.bulletPicks
    val rifleId = st.rifle?.id
    AppState.busy("Importing…") {
        val reports = ArrayList<ImportReport>()
        try {
            for ((sid, entries) in bySource) {
                val text = st.texts[sid] ?: continue
                reports += ProfileBrowser.readerFor(text).import(text, s, BrowsePick(entries, picks, rifleId, st.putOn.ifEmpty { null }, ambiguousRifleId))
            }
        } catch (e: Exception) {
            AppState.changed()
            AppState.alert("Import failed", e.message ?: e.toString())
            return@busy
        }
        AppState.changed()
        val ids = picked.filter { it.kind == BrowseKind.AMMO }.map { it.recordId }.toSet()
        val toCheck = s.loads(null).filter { l -> (l.id in ids || l.externalRef?.removePrefix(EmpiricalLink.PREFIX) in ids) && LoadFlags.list(l).isNotEmpty() }
        val next = if (toCheck.isEmpty()) "" else
            "\n\nNext: open the ammo marked Check (${toCheck.size}), check the zero and the muzzle velocity where marked, and tap Save."
        val text = reports.joinToString("\n\n") { ReportText.long(it).trim() }.ifBlank { "Nothing to change." }
        st.ticks = emptySet()
        AppState.alert("Imported", text + next)
        st.load()
    }
}
