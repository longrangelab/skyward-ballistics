package com.longrange.dragcurve.web.screens.gear

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.Units
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.longrange.dragcurve.exchange.BulletGroups
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.ui.calc.BulletBook
import com.longrange.dragcurve.ui.calc.BulletSearch
import com.longrange.dragcurve.ui.calc.RifleText
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Icons
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.ScreenFrame
import com.longrange.dragcurve.web.ScreenId

private class Item(val id: String, val title: String, val subtitle: String, val tag: String? = null,
                   val selected: Boolean = false, val showMenu: Boolean = true)

@Composable
private fun ProfileList(
    items: List<Item>, state: LazyListState, menu: List<String>, onClick: (Item) -> Unit, onMenu: (Item, Int) -> Unit,
    bottomRoom: Boolean, empty: @Composable () -> Unit,
) {
    if (items.isEmpty()) { Column(Modifier.fillMaxWidth().widthIn(max = 720.dp)) { empty() }; return }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = if (bottomRoom) 96.dp else 24.dp)) {
        items(items, key = { it.id }) { it ->
            Column {
                ProfileRow(it.title, it.subtitle, it.tag, it.selected,
                    menu = if (it.showMenu) menu.mapIndexed { i, m -> m to { onMenu(it, i) } } else emptyList()) { onClick(it) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun BoxScope.AddButton(text: String, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        icon = { Icon(Icons.add, contentDescription = null) }, text = { Text(text, style = MaterialTheme.typography.labelLarge) },
    )
}

private class ListState { val list = LazyListState() }

@Composable
fun RiflesScreen(route: Route) {
    val pick = route.flag("pick")
    val st = routeState(route) { ListState() }
    val rev = AppState.rev
    val store = AppState.store
    val items = remember(rev) {
        val selId = store.selection().first
        store.rifles().map { r ->
            Item(r.id, r.name, RifleText.subtitle(r) + " · ${store.loads(r.id).size} ammo",
                tag = if (isEmpirical(r.externalRef)) "Empirical" else null, selected = r.id == selId)
        }
    }
    fun openLoads(id: String) = AppState.open(ScreenId.LOADS, "rifle" to id, "pick" to (if (pick) "true" else null))

    ScreenFrame("Firearms", route, scroll = false, actions = {
        BrowseAction { openProfileBrowser() }
        ToolbarMenu(listOf("Import from another calculator app" to { AppState.open(ScreenId.IMPORT_FROM_APP) }))
    }) {
        Box(Modifier.fillMaxSize()) {
            ProfileList(items, st.list, listOf("Edit", "Ammo", "Duplicate", "Delete"),
                onClick = { item ->
                    if (pick) {
                        val (curR, curL) = store.selection()
                        val loadId = if (curR == item.id) curL else store.loads(item.id).firstOrNull()?.id
                        store.saveSelection(item.id, loadId)
                        AppState.changed()
                        AppState.finish(item.id)
                    } else openLoads(item.id)
                },
                onMenu = { item, i ->
                    when (i) {
                        0 -> editFirearm(item.id)
                        1 -> openLoads(item.id)
                        2 -> store.rifles().firstOrNull { it.id == item.id }?.let { duplicateFirearm(it) }
                        3 -> UndoDelete.deleteFirearm(item.id)
                    }
                }, bottomRoom = true,
            ) {
                EmptyList("You have no firearms yet.\n\nTap \"Add Firearm\" to set up your first one.", "Add Firearm", { editFirearm(null) },
                    "or browse a database") { openProfileBrowser() }
            }
            AddButton("Add Firearm") { editFirearm(null) }
        }
    }
}

@Composable
fun LoadsScreen(route: Route) {
    val pick = route.flag("pick")
    val rifleId = route.arg("rifle")
    val st = routeState(route) { ListState() }
    val rev = AppState.rev
    val tnfReady = AmmoTnf.ready
    val store = AppState.store
    val rifle = remember(rev) { rifleId?.let { id -> store.rifles().firstOrNull { it.id == id } } }
    LaunchedEffect(rifle == null) { if (rifle == null && AppState.top === route) AppState.back() }
    if (rifle == null || rifleId == null) { ScreenFrame("Ammo", route) {}; return }
    val items = remember(rev, tnfReady) {
        val (selR, selL) = store.selection()
        store.loads(rifleId).map { l ->
            Item(l.id, l.name, ammoSubtitle(l, withBulletFlag = true, tnf = false),
                tag = if (isEmpirical(l.externalRef)) "Empirical" else null, selected = l.id == selL && selR == rifleId)
        }
    }
    fun edit(id: String) = AppState.open(ScreenId.LOAD_EDIT, "id" to id, "rifle" to rifleId)

    ScreenFrame("Ammo — ${rifle.name}", route, scroll = false, actions = { BrowseAction { openProfileBrowser(rifleId) } }) {
        Box(Modifier.fillMaxSize()) {
            ProfileList(items, st.list, listOf("Edit", "Duplicate", "Delete"),
                onClick = { item ->
                    if (pick) {
                        store.saveSelection(rifleId, item.id)
                        RecentGear.used(rifleId, item.id)
                        AppState.changed()
                        AppState.finish(item.id)
                        val under = AppState.stack.lastOrNull()
                        if (under != null && under.id == ScreenId.RIFLES && under.flag("pick")) AppState.finish(rifleId)
                    } else edit(item.id)
                },
                onMenu = { item, i ->
                    when (i) {
                        0 -> edit(item.id)
                        1 -> store.loads(rifleId).firstOrNull { it.id == item.id }?.let { duplicateAmmo(it) }
                        2 -> UndoDelete.deleteAmmo(item.id)
                    }
                }, bottomRoom = true,
            ) {
                EmptyList("This firearm has no ammo yet.\n\nTap \"Add Ammo\" to add the ammo you shoot in it.", "Add Ammo", { addAmmo(rifleId) },
                    "or browse a database") { openProfileBrowser(rifleId) }
            }
            AddButton("Add Ammo") { addAmmo(rifleId) }
        }
    }
}

private class BulletListState(filter: Int, query: String, cartridge: String? = null) {
    var filter by mutableStateOf(filter)
    /** The cartridge picked in the factory ammo list; null is every cartridge. */
    var cartridge by mutableStateOf(cartridge)
    var query by mutableStateOf(query)
    val list = LazyListState()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulletLibraryScreen(route: Route) {
    val copySource = route.flag("copySource")
    val unified = route.flag("unified")
    // Factory ammo's own list: a box of ammo you buy is kept apart from the bullets.
    val factory = route.flag("factory")
    val pick = copySource || unified || route.flag("pick")
    val startFilter = (route.arg("filter")?.toIntOrNull() ?: 0).coerceIn(0, 2)
    val store = AppState.store
    val st = routeState(route) {
        BulletListState(if (unified) 0 else startFilter, route.arg("query") ?: "",
            route.arg("cartridge")?.let { c -> com.longrange.dragcurve.exchange.FactoryAmmo.cartridgeFor(com.longrange.dragcurve.exchange.FactoryAmmo.only(store.libraryBullets() + store.userBullets()), c) })
    }
    val title = when {
        factory -> if (pick) "Choose the factory ammo" else "Factory ammo"
        unified -> "Choose the bullet"
        copySource -> "Copy from a bullet"
        pick -> "Bullet"
        startFilter == 2 -> "My bullets"
        else -> "Bullet library"
    }
    val rev = AppState.rev
    val sourcesRev = BulletSources.rev
    val all = remember(rev) {
        val both = BulletBook.ordered(store.userBullets() + store.libraryBullets())
        if (factory) com.longrange.dragcurve.exchange.FactoryAmmo.only(both) else com.longrange.dragcurve.exchange.FactoryAmmo.bulletsOnly(both)
    }
    val cartridges = remember(all) { if (factory) com.longrange.dragcurve.exchange.FactoryAmmo.cartridges(all) else emptyList() }
    val grouped = remember(all, st.filter, st.cartridge, sourcesRev) {
        val pool = if (factory) all.filter { com.longrange.dragcurve.exchange.FactoryAmmo.inCartridge(it, st.cartridge) }
            else all.filter { st.filter == 0 || (st.filter == 1) == (it.source == "library") }
        BulletGroups.group(pool, BulletSources.preferred())
    }
    val q = st.query
    val groups = remember(grouped, q) { grouped.filter { g -> g.members.any { BulletSearch.matches(it, q) } } }
    val items = remember(groups, unified) {
        groups.map { g ->
            val b = g.default
            val also = g.others.map { BulletSearch.sourceLabel(it) }.distinct().takeIf { it.isNotEmpty() }?.let { "also in " + it.joinToString(", ") }
            val settings = AppState.settings
            val sub = if (factory) listOfNotNull(b.caliber.takeIf { it.isNotBlank() },
                com.longrange.dragcurve.exchange.FactoryAmmo.boxFps(b)?.let { "box " + Num.trim(Units.toDisplay(Quantity.VELOCITY, it, settings), 0) + " " + Units.label(Quantity.VELOCITY, settings) },
                Num.trim(b.weightGr, 1) + " gr", b.bcPoints.firstOrNull()?.let { "${b.dragModel.name} ${Num.trim(it.bc, 3)}" }).joinToString(" · ")
                else listOfNotNull(b.caliber.takeIf { it.isNotBlank() }, BulletSearch.subtitle(b), also).joinToString(" · ")
            Item(b.id, BulletSearch.title(b), sub,
                tag = if (unified) BulletSearch.sourceLabel(b) else if (b.source == "library") null else "mine", showMenu = g.others.isNotEmpty())
        }
    }

    fun openEditor(copyFrom: String?) {
        if (pick) AppState.open(ScreenId.BULLET_EDIT, "copyFrom" to copyFrom, "return" to "true") { id -> if (id != null) AppState.finish(id) }
        else AppState.open(ScreenId.BULLET_EDIT, "copyFrom" to copyFrom)
    }

    fun addBullet() {
        if (all.isEmpty()) { openEditor(null); return }
        AppState.choose("Add bullet", listOf("Start blank", "Copy from a bullet…")) { which ->
            if (which == 0) openEditor(null)
            else AppState.open(ScreenId.BULLET_LIBRARY, "copySource" to "true") { id -> if (id != null) openEditor(id) }
        }
    }

    fun chooseSource(id: String) {
        val g = groups.firstOrNull { it.default.id == id } ?: return
        val labels = g.members.map { "${BulletSearch.sourceLabel(it)}: ${BulletGroups.dataKind(it)}" }
        AppState.choose(BulletSearch.title(g.default), labels, selected = 0) { i ->
            val b: Bullet = g.members[i]
            BulletSources.setPreferred(g.key, b.id)
            if (pick) AppState.finish(b.id)
        }
    }

    ScreenFrame(title, route, scroll = false,
        actions = { if (!copySource && !unified && !factory) ToolbarMenu(listOf("Import bullet library…" to { BulletLibraryImport.pickAndImport() })) },
        bottom = if (unified) ({
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                com.longrange.dragcurve.web.BigButton("Enter my own BC") { AppState.finish("manual") }
            }
        }) else null,
    ) {
        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = st.query, onValueChange = { st.query = it }, singleLine = true,
                placeholder = { Text(when { factory -> "Search factory ammo: brand, name, 40gr…"; unified -> "Search bullets: maker, name, calibre, 140gr…"; else -> "Search name, maker, caliber, 105gr…" }) },
                leadingIcon = { Icon(Icons.search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), shape = RoundedCornerShape(12.dp),
            )
            if (factory) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf<String?>(null) + cartridges).forEach { c ->
                    FilterChip(selected = st.cartridge == c, onClick = { st.cartridge = c }, label = { Text(c ?: "All", style = MaterialTheme.typography.labelLarge) })
                }
            }
            else if (!unified) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Library", "My bullets").forEachIndexed { i, t ->
                    FilterChip(selected = st.filter == i, onClick = { st.filter = i }, label = { Text(t, style = MaterialTheme.typography.labelLarge) })
                }
            }
            if (!copySource && !unified && !factory) Button(onClick = { addBullet() }, shape = RoundedCornerShape(26.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).heightIn(min = 52.dp)) {
                Icon(Icons.add, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (pick) "Add a new bullet" else "Add bullet", style = MaterialTheme.typography.titleSmall)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                ProfileList(items, st.list, listOf("Choose the data source…"),
                    onClick = { item ->
                        if (pick) AppState.finish(item.id)
                        else AppState.open(ScreenId.BULLET_EDIT, "id" to item.id)
                    },
                    onMenu = { item, _ -> chooseSource(item.id) }, bottomRoom = false,
                ) {
                    val factoryMatches = remember(rev, q, unified) { if (unified && q.isNotBlank()) com.longrange.dragcurve.exchange.FactoryAmmo.only(store.libraryBullets()).count { BulletSearch.matches(it, q) } else 0 }
                    when {
                        factory && all.isEmpty() -> EmptyList("No factory ammo yet.\n\nIt comes with the component library: download it under More › Libraries.")
                        factory -> EmptyList("No factory ammo matches.\n\nTry fewer words, or tap \"All\" to see every cartridge.")
                        unified && factoryMatches > 0 -> EmptyList("No bullets match, but $factoryMatches factory ammo do. Factory ammo has its own list.",
                            "Choose factory ammo", { AppState.finish("factory") })
                        unified && all.isEmpty() -> EmptyList("No bullet library imported, and no bullets of your own yet.\n\nThat is fine: tap \"Enter my own BC\" below and type the BC from the box.")
                        unified -> EmptyList("No bullet matches your search.\n\nTry fewer words, or tap \"Enter my own BC\" below.")
                        st.filter == 2 && q.isBlank() -> EmptyList("Your bullets — add the bullets you shoot, with their BCs. They're saved on this phone and in your backups.")
                        !BulletLibraryImport.hasLibrary() && st.filter != 2 && q.isBlank() ->
                            EmptyList("No bullet library imported yet.\n\nImport a Skyward Ballistics bullet library file (skyward-library JSON of kind \"bullets\"; " +
                                "older arcledger-library and dragcurve-library files work too). You can still add your own bullets with Add Bullet.",
                                "Import bullet library…", { BulletLibraryImport.pickAndImport() })
                        else -> EmptyList("No bullets match your search.\n\nTry fewer words, or tap \"Add Bullet\" to enter your own.")
                    }
                }
            }
        }
    }
}
