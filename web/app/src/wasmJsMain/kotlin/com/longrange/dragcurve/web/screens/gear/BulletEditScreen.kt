package com.longrange.dragcurve.web.screens.gear

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.DragModel
import com.longrange.dragcurve.model.Libraries
import com.longrange.dragcurve.ui.calc.BulletBook
import com.longrange.dragcurve.ui.calc.BulletSearch
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.ChoiceRow
import com.longrange.dragcurve.web.CustomRow
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Foldable
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.InfoRow
import com.longrange.dragcurve.web.NavRow
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.NumberRow
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.ScreenId
import com.longrange.dragcurve.web.TextRow
import com.longrange.dragcurve.web.ToolbarText
import com.longrange.dragcurve.web.sky

private class BulletDraft(val isNew: Boolean, start: Bullet, val copied: Boolean) {
    var b by mutableStateOf(start)
    val rows = mutableStateListOf<BcRow>().apply { addAll(BcRows.drafts(start.bcPoints)) }
    var moreOpen by mutableStateOf(start.noseLengthIn != null)
    val readOnly = start.source == "library"
    var initial: Any = snapshot()

    fun snapshot(): Any = listOf(b, BcRows.values(rows))
    val dirty: Boolean get() = !readOnly && (copied || snapshot() != initial)
}

private fun originText(b: Bullet): String? {
    val p = b.provenance
    val lines = listOfNotNull(
        b.collection.takeIf { it.isNotBlank() }?.let { "Library: $it" },
        p?.source?.takeIf { it.isNotBlank() }?.let { "Source: $it" },
        p?.method?.takeIf { it.isNotBlank() }?.let { "Method: $it" },
        p?.date?.takeIf { it.isNotBlank() }?.let { "Date: $it" },
        p?.license?.takeIf { it.isNotBlank() }?.let { "Licence / terms: $it" },
        p?.url?.takeIf { it.isNotBlank() }?.let { "From: $it" },
    )
    return lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
}

private object NoBullet

@Composable
fun BulletEditScreen(route: Route) {
    val holder = routeState(route) {
        val store = AppState.store
        val existing = route.arg("id")?.let { store.bullet(it) }
        val copied = if (existing == null) route.arg("copyFrom")?.let { store.bullet(it) }
            ?.let { BulletBook.copyOf(it, newId("bullet"), store.userBullets().map { u -> u.name }) } else null
        if (route.arg("id") != null && existing == null) NoBullet
        else BulletDraft(existing == null, existing ?: copied ?: Bullet(id = newId("bullet"), name = "", diameterIn = 0.308, weightGr = 175.0,
            dragModel = DragModel.G7), copied != null)
    }
    if (holder !is BulletDraft) {
        LaunchedEffect(Unit) { if (AppState.top === route) AppState.back() }
        GearFrame("Bullet") {}
        return
    }
    val st: BulletDraft = holder
    val store = AppState.store

    fun save() {
        var out = st.b.copy(name = st.b.name.trim(), maker = st.b.maker.trim(), caliber = st.b.caliber.trim())
        if (out.name.isEmpty()) return AppState.alert("Missing name", "Give the bullet a name.")
        BulletBook.diameterProblem(out.diameterIn)?.let { return AppState.alert("Diameter", "$it.") }
        BulletBook.weightProblem(out.weightGr)?.let { return AppState.alert("Weight", "$it.") }
        BulletBook.bcProblem(st.rows.map { it.draft() })?.let { return AppState.alert("Ballistic coefficient", "$it.") }
        val blank = st.rows.all { it.bc == null && it.minVelFps == null }
        if (out.dragModel == DragModel.CUSTOM && blank) out = out.copy(bcPoints = emptyList())
        else {
            val (r, err) = BcRows.finish(st.rows)
            if (r == null) return AppState.alert("Ballistic coefficient", err ?: "Check the BC rows.")
            out = out.copy(bcPoints = r)
        }
        val saved = store.saveUserBullet(out)
        st.initial = st.snapshot()
        AppState.changed()
        if (route.flag("return")) AppState.finish(saved.id) else AppState.back()
    }

    fun copyToMine() {
        val copy = store.saveUserBullet(BulletBook.copyOf(st.b, newId("bullet"), store.userBullets().map { it.name }))
        AppState.changed()
        AppState.stack[AppState.stack.lastIndex] = Route(ScreenId.BULLET_EDIT, mapOf("id" to copy.id))
    }

    fun delete() {
        val saved = store.userBullets().firstOrNull { it.id == st.b.id }
        if (store.deleteBullet(st.b.id)) {
            AppState.changed()
            AppState.back()
            if (saved != null) UndoDelete.show("Deleted \"${saved.name}\"", Libraries(bullets = listOf(saved)))
        } else AppState.alert("Bullet in use", "Some ammo still uses this bullet. Change or delete that ammo first.")
    }

    fun removeFromLibrary() {
        if (store.loads(null).any { it.bulletId == st.b.id }) return AppState.alert("Bullet in use", "Some ammo still uses this bullet. Change or delete that ammo first.")
        AppState.confirm("Remove from library?", "\"${BulletSearch.title(st.b)}\" is removed from this device's bullet library, and sync removes it from your other devices.", "Remove", danger = true) {
            if (store.removeLibraryBullet(st.b.id)) { AppState.changed(); AppState.back() }
            else AppState.alert("Bullet in use", "Some ammo still uses this bullet. Change or delete that ammo first.")
        }
    }

    /** Starts ammo with this bullet, so a bullet you made (or found in the library) can be shot from a firearm. */
    fun makeAmmo() {
        if (st.dirty) return AppState.alert("Save the bullet first", "Save your changes to this bullet, then make ammo with it.")
        val rifles = store.rifles()
        fun open(rifleId: String) = AppState.open(ScreenId.LOAD_EDIT, "rifle" to rifleId, "bullet" to st.b.id)
        when (rifles.size) {
            0 -> AppState.alert("Add a firearm first", "Ammo belongs to a firearm. Add one in My Gear, then make ammo with this bullet.")
            1 -> open(rifles[0].id)
            else -> AppState.choose("Which firearm is this ammo for?", rifles.map { it.name }, subs = rifles.map { it.cartridge.ifBlank { null } }) { i -> open(rifles[i].id) }
        }
    }

    val removable = st.readOnly && store.libraryBullets().any { it.id == st.b.id } && !com.longrange.dragcurve.exchange.ComponentLibrary.managed(st.b)
    val title = when { st.readOnly -> BulletSearch.title(st.b); st.isNew -> "Add bullet"; else -> "Edit Bullet" }
    GearFrame(title, onBack = { leaveEditor(st.dirty) }, actions = {
        if (st.readOnly) ToolbarMenu(listOf("Copy to my bullets" to { copyToMine() }) + (if (removable) listOf("Remove from library" to { removeFromLibrary() }) else emptyList()))
        else {
            ToolbarText("Save") { save() }
            if (!st.isNew) ToolbarMenu(listOf("Delete" to { delete() }))
        }
    }) {
        if (!st.isNew) Group {
            if (com.longrange.dragcurve.exchange.FactoryAmmo.isFactoryAmmo(st.b)) NavRow("Add this ammo to a firearm", first = true, sub = "Choose the firearm; the box speed fills in, then set your zero") { makeAmmo() }
            else NavRow("Make ammo with this bullet", first = true, sub = "Choose the firearm, then set the speed and zero") { makeAmmo() }
        }
        if (st.readOnly) LibraryBullet(st.b) else EditableBullet(st)
        EndSpace()
    }
}

@Composable
private fun LibraryBullet(b: Bullet) {
    val settings = AppState.settings
    val factory = com.longrange.dragcurve.exchange.FactoryAmmo.isFactoryAmmo(b)
    Header(if (factory) "Factory ammo" else "Bullet")
    Group {
        InfoRow("Maker", b.maker.ifBlank { "—" }, first = true)
        InfoRow(if (factory) "Cartridge" else "Caliber", b.caliber.ifBlank { "—" })
        com.longrange.dragcurve.exchange.FactoryAmmo.boxFps(b)?.let { InfoRow("Box speed", Num.trim(com.longrange.dragcurve.ui.calc.Units.toDisplay(Quantity.VELOCITY, it, settings), 0) + " " +
            com.longrange.dragcurve.ui.calc.Units.label(Quantity.VELOCITY, settings), sub = "What the maker prints; your rifle's speed may differ") }
        if (!factory && b.category.isNotBlank()) InfoRow("Type", b.category)
        InfoRow("Diameter", Num.trim(b.diameterIn, 3) + " in")
        InfoRow("Weight", Num.trim(b.weightGr, 1) + " gr")
        InfoRow("Length", b.lengthIn?.let { Num.trim(it, 4) + " in" } ?: "—")
        b.noseLengthIn?.let { InfoRow("Nose length", Num.trim(it, 4) + " in") }
    }
    if (b.dragCurve.size >= 2) {
        Header("Measured drag curve")
        Group { DragCurveRows(b.dragCurve) }
        com.longrange.dragcurve.ui.calc.BcSelection.curveProblem(b)?.let { Problem("⚠ This drag curve can't be right. $it") }
    }
    com.longrange.dragcurve.engine.DragCheck.bullet(b).rows?.let { Problem("⚠ These BC rows can't be right. $it") }
    if (b.bcPoints.isNotEmpty()) {
        Header("All-season BC rows (${b.dragModel.takeIf { it != DragModel.CUSTOM } ?: DragModel.G7})")
        Group { MultiInfoRow("BC  ≥ min vel", bcRowsText(b.bcPoints, settings), first = true) }
    }
    listOf("cold", "mild", "hot").forEach { s ->
        b.seasonalBcPoints[s]?.takeIf { it.isNotEmpty() }?.let { r ->
            Header("$s-weather BC rows (G7)")
            Group { MultiInfoRow("BC  ≥ min vel", bcRowsText(r, settings), first = true) }
        }
    }
    originText(b)?.let { Header("Where this data came from"); Note(it) }
    if (b.notes.isNotBlank()) { Header("Notes"); Note(b.notes) }
    Note("Library bullets are read-only. Use the menu (the three dots) → Copy to my bullets to make an editable copy.")
}

@Composable
private fun Problem(text: String?) {
    if (text == null) return
    Text(text, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp), color = sky.warn,
        style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun EditableBullet(st: BulletDraft) {
    val b = st.b
    Header("Bullet")
    Group {
        TextRow("Name", b.name, { v -> st.b = st.b.copy(name = v) }, first = true, hint = "e.g. 140 ELD-M")
        TextRow("Maker", b.maker, { v -> st.b = st.b.copy(maker = v) }, hint = "optional")
        TextRow("Caliber", b.caliber, { v -> st.b = st.b.copy(caliber = v) }, hint = "optional, e.g. 6.5 mm")
    }
    Header("Dimensions")
    Group {
        val dProblem = BulletBook.diameterProblem(b.diameterIn)
        NumberRow("Diameter", Quantity.BULLET_LENGTH, b.diameterIn.takeIf { it > 0 }, { v -> st.b = st.b.copy(diameterIn = v ?: 0.0) }, first = true,
            sub = if (dProblem == null) "Across the bullet, from the box (for example 0.264)" else null)
        Problem(dProblem)
        val wProblem = BulletBook.weightProblem(b.weightGr)
        NumberRow("Weight", Quantity.WEIGHT, b.weightGr.takeIf { it > 0 }, { v -> st.b = st.b.copy(weightGr = v ?: 0.0) },
            sub = if (wProblem == null) "Bullet weight in grains, from the box" else null)
        Problem(wProblem)
        NumberRow("Length", Quantity.BULLET_LENGTH, b.lengthIn, { v -> st.b = st.b.copy(lengthIn = v?.takeIf { it > 0 }) }, hint = "optional",
            sub = "Used for stability and spin drift. Estimated if left blank")
    }
    Foldable("More", b.noseLengthIn?.let { "Nose length ${Num.trim(it, 3)} in" } ?: "Nose length (optional)", st.moreOpen, { st.moreOpen = it }) {
        NumberRow("Nose length", Quantity.BULLET_LENGTH, b.noseLengthIn, { v -> st.b = st.b.copy(noseLengthIn = v?.takeIf { it > 0 }) }, hint = "optional",
            sub = "Tip to where the bullet reaches full diameter. Kept for reference; the calculation doesn't use it")
    }
    val hasCurve = b.dragCurve.size >= 2
    val models = (if (hasCurve) listOf(DragModel.CUSTOM) else emptyList()) + listOf(DragModel.G1, DragModel.G7, DragModel.RA4)
    val names = models.map { when (it) { DragModel.CUSTOM -> "Measured drag curve"; DragModel.RA4 -> "RA4 (rimfire)"; else -> it.name } }
    Header("Drag model")
    Group {
        ChoiceRow("Drag model", names, models.indexOf(b.dragModel).coerceAtLeast(0), { i -> st.b = st.b.copy(dragModel = models[i]) },
            first = true, sub = "The kind of BC printed on the box: G1, G7, or RA4 for rimfire")
    }
    if (b.dragModel == DragModel.CUSTOM && hasCurve) {
        Group { DragCurveRows(b.dragCurve) }
        com.longrange.dragcurve.ui.calc.BcSelection.curveProblem(b)?.let { Problem("⚠ This drag curve can't be right. $it Switch to G1, G7 or RA4 and enter the BC.") }
    }
    Header("Ballistic coefficient (BC)")
    Group { CustomRow(first = true) { BcRowsEditor(st.rows) } }
    val bcProblem = BulletBook.bcProblem(st.rows.map { it.draft() })
    Text(bcProblem ?: "The BC applies at and above this speed; one row must be 0.",
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium,
        color = if (bcProblem != null) sky.warn else MaterialTheme.colorScheme.onSurfaceVariant)
    Note(BC_HINT + if (b.dragModel == DragModel.CUSTOM) " Optional with a measured curve." else "")
    Header("Notes")
    Group { TextRow(null, b.notes, { v -> st.b = st.b.copy(notes = v) }, first = true, hint = "Notes", multiline = true) }
    originText(b)?.let { Header("Where this data came from"); Note(it) }
}
