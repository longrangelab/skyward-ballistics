package com.longrange.dragcurve.web.screens.gear

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.longrange.dragcurve.exchange.BulletGroups
import com.longrange.dragcurve.exchange.EmpiricalLink
import com.longrange.dragcurve.exchange.Ep
import com.longrange.dragcurve.exchange.EpCatalog
import com.longrange.dragcurve.model.Atmosphere
import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.DragModel
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Recipe
import com.longrange.dragcurve.ui.calc.BcSelection
import com.longrange.dragcurve.ui.calc.BulletSearch
import com.longrange.dragcurve.ui.calc.DragSource
import com.longrange.dragcurve.ui.calc.LoadFlags
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.RecipeText
import com.longrange.dragcurve.ui.calc.TempDraft
import com.longrange.dragcurve.ui.calc.TempMode
import com.longrange.dragcurve.ui.calc.TempRows
import com.longrange.dragcurve.ui.calc.ZeroWeatherText
import com.longrange.dragcurve.engine.TempSpeeds
import com.longrange.dragcurve.web.OutlineButton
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
import com.longrange.dragcurve.web.SwitchRow
import com.longrange.dragcurve.web.TextRow
import com.longrange.dragcurve.web.ToolbarText
import kotlinx.coroutines.delay

private fun newBullet(id: String) = Bullet(id = id, name = "", diameterIn = 0.308, weightGr = 175.0, dragModel = DragModel.G7)

/** One extra temperature row, with a key that keeps its text boxes in place when another row is removed. */
private class TempItem(val key: Int, val d: TempDraft)

private class LoadDraft(val isNew: Boolean, load: Load, bullet: Bullet, src: DragSource, editModel: DragModel, rows: List<BcRow>, bulletIsNew: Boolean) {
    var load by mutableStateOf(load)
    var bullet by mutableStateOf(bullet)
    var src by mutableStateOf(src)
    var editModel by mutableStateOf(editModel)
    val rows = mutableStateListOf<BcRow>().apply { addAll(rows) }
    var bulletIsNew by mutableStateOf(bulletIsNew)
    var recipeOpen by mutableStateOf(load.recipe != null)
    private var nextKey = 0
    val temps = mutableStateListOf<TempItem>().apply { addAll(TempRows.drafts(load.tempSpeeds).map { TempItem(nextKey++, it) }) }
    var tempMode by mutableStateOf(TempMode.of(load))
    var initial: Any = snapshot()

    fun snapshot(): Any = listOf(load, bullet, src, editModel, BcRows.values(rows), temps.map { it.d }, tempMode)

    fun addTemp() { temps.add(TempItem(nextKey++, TempDraft())) }
    fun setTemp(item: TempItem, f: TempDraft.() -> TempDraft) {
        val i = temps.indexOfFirst { it.key == item.key }
        if (i >= 0) temps[i] = TempItem(item.key, temps[i].d.copy().f())
    }

    val isLibrary get() = bullet.source == "library"

    val rowsEditable get() = src == DragSource.CUSTOM || (src == DragSource.BULLET && !isLibrary)

    fun setRows(list: List<BcPoint>) { rows.clear(); rows.addAll(BcRows.drafts(list)) }

    fun shownRows(s: DragSource) = when (s) {
        DragSource.COLD, DragSource.MILD, DragSource.HOT -> bullet.seasonalBcPoints[s.season].orEmpty()
        else -> bullet.bcPoints
    }

    fun resetDrag(s: DragSource) {
        src = s
        editModel = bullet.dragModel.takeIf { it != DragModel.CUSTOM } ?: DragModel.G7
        setRows(shownRows(s))
    }

    fun draftFlight(): Pair<Load, Bullet>? = runCatching {
        var b = bullet
        if (LoadFlags.mvNeeded(load)) return null
        var finalRows: List<BcPoint> = emptyList()
        if (rowsEditable) finalRows = BcRows.finish(rows).first ?: return null
        if (!isLibrary && src == DragSource.BULLET) b = b.copy(dragModel = editModel, bcPoints = finalRows)
        if (!isLibrary && src == DragSource.CUSTOM && b.bcPoints.isEmpty() && b.dragCurve.size < 2) b = b.copy(dragModel = editModel, bcPoints = finalRows)
        BcSelection.apply(load, b, src, editModel, finalRows) to b
    }.getOrNull()

    fun recipe() = load.recipe ?: Recipe()
    fun setRecipe(f: Recipe.() -> Recipe) { load = load.copy(recipe = recipe().f().takeIf { !it.isEmpty }) }
    fun zeroAtmo(f: Atmosphere.() -> Atmosphere) { load.zeroAtmosphere?.let { load = load.copy(zeroAtmosphere = it.f()) } }

    fun useBullet(b: Bullet, keepDrag: Boolean) {
        val keep = keepDrag && src in BcSelection.choices(b)
        bullet = b; bulletIsNew = false
        load = com.longrange.dragcurve.exchange.FactoryAmmo.withBoxSpeed(load.copy(bulletId = b.id), b, isNew)
        if (!keep) resetDrag(BcSelection.default(b))
        else if (src != DragSource.CUSTOM) resetDrag(src)
    }

    fun enterOwnBc() {
        if (bulletIsNew && bullet.name.isBlank()) return
        bullet = if (isLibrary) bullet.copy(id = newId("bullet"), source = "user", libraryOrder = null, seasonalBcPoints = emptyMap(),
            dragCurve = emptyList(), dragModel = DragModel.G7, name = "")
        else newBullet(newId("bullet"))
        bulletIsNew = true
        load = load.copy(bulletId = bullet.id)
        src = DragSource.BULLET; editModel = DragModel.G7; setRows(bullet.bcPoints)
    }

    companion object {
        fun open(route: Route): LoadDraft? {
            val store = AppState.store
            val rifleId = route.arg("rifle")
            val existing = route.arg("id")?.let { id -> store.loads(null).firstOrNull { it.id == id } }
            if (existing == null && rifleId == null) return null
            val fromLibrary = route.arg("bullet")?.let { store.bullet(it) }
            return when {
                existing != null -> {
                    val found = store.bullet(existing.bulletId)
                    val bullet = found ?: newBullet(existing.bulletId)
                    val src = if (found == null) DragSource.CUSTOM else BcSelection.detect(existing, found)
                    val model = existing.dragModelOverride?.takeIf { it != DragModel.CUSTOM }
                        ?: bullet.dragModel.takeIf { it != DragModel.CUSTOM } ?: DragModel.G7
                    LoadDraft(false, existing, bullet, src, model, BcRows.drafts(existing.bcPointsOverride ?: bullet.bcPoints), found == null)
                }
                fromLibrary != null -> {
                    val load = com.longrange.dragcurve.exchange.FactoryAmmo.withBoxSpeed(Load(id = newId("load"), rifleId = rifleId!!, name = BulletSearch.title(fromLibrary),
                        bulletId = fromLibrary.id, muzzleVelocityFps = com.longrange.dragcurve.exchange.FactoryAmmo.NEW_AMMO_FPS), fromLibrary, true)
                    LoadDraft(true, load, fromLibrary, DragSource.BULLET, DragModel.G7, emptyList(), false).apply {
                        resetDrag(BcSelection.default(fromLibrary)); initial = snapshot()
                    }
                }
                else -> {
                    val bullet = newBullet(newId("bullet"))
                    val load = Load(id = newId("load"), rifleId = rifleId!!, name = "", bulletId = bullet.id, muzzleVelocityFps = 2800.0)
                    LoadDraft(true, load, bullet, DragSource.BULLET, DragModel.G7, listOf(BcRow.of(null, 0.0)), true)
                }
            }
        }
    }
}

private object NoLoad

@Composable
fun LoadEditScreen(route: Route) {
    val holder = routeState(route) { LoadDraft.open(route) ?: NoLoad }
    if (holder !is LoadDraft) {
        LaunchedEffect(Unit) { if (AppState.top === route) AppState.back() }
        GearFrame("Ammo") {}
        return
    }
    val st: LoadDraft = holder
    val store = AppState.store
    val rev = AppState.rev
    val settings = AppState.settings
    val l = st.load
    val b = st.bullet

    fun save() {
        var out = st.load.copy(name = st.load.name.trim())
        var bul = st.bullet
        if (out.name.isEmpty()) return AppState.alert("Missing name", "Give the ammo a profile name.")
        if (out.muzzleVelocityFps < 300 || out.muzzleVelocityFps > 6000) return AppState.alert("Muzzle velocity", "Enter a muzzle velocity between 300 and 6000 fps.")
        if (bul.diameterIn < 0.1 || bul.diameterIn > 1.0) return AppState.alert("Bullet diameter", "Enter the bullet diameter in inches (e.g. 0.264).")
        if (bul.weightGr <= 0) return AppState.alert("Bullet weight", "Enter the bullet weight in grains.")
        if (out.zeroRangeYd <= 0) return AppState.alert("Zero range", "Enter the zero range.")

        var finalRows: List<BcPoint> = emptyList()
        if (st.rowsEditable) {
            val (r, err) = BcRows.finish(st.rows)
            if (r == null) return AppState.alert("Ballistic coefficient", err ?: "Check the BC rows.")
            finalRows = r
        }
        if (st.src == DragSource.CURVE && bul.dragCurve.size < 2) return AppState.alert("Drag", "This bullet has no measured drag curve.")
        val (tempRows, tempErr) = if (st.tempMode == TempMode.TABLE) TempRows.finish(st.temps.map { it.d }) else emptyList<com.longrange.dragcurve.model.TempSpeed>() to null
        if (tempRows == null) return AppState.alert("Ammo temperature", tempErr ?: "Check the temperature rows.")
        if (st.tempMode == TempMode.TABLE && tempRows.isEmpty()) return AppState.alert("Ammo temperature", TempMode.NEEDS_ROWS)
        out = TempMode.keepOnly(out.copy(tempSpeeds = tempRows), st.tempMode)
        TempSpeeds.problem(out)?.let { return AppState.alert("Ammo temperature", it) }

        if (!st.isLibrary) {
            if (st.src == DragSource.BULLET) bul = bul.copy(dragModel = st.editModel, bcPoints = finalRows)
            if (bul.name.isBlank()) bul = bul.copy(name = out.name)
            if (st.src == DragSource.CUSTOM && bul.bcPoints.isEmpty() && bul.dragCurve.size < 2) bul = bul.copy(dragModel = st.editModel, bcPoints = finalRows)
            val stored = store.bullet(bul.id)
            if (stored == null || stored != bul) {
                val sharedWithOthers = stored != null && store.loads(null).any { it.bulletId == bul.id && it.id != out.id }
                if (sharedWithOthers) bul = bul.copy(id = newId("bullet"), name = bul.name + " (" + out.name + ")")
                bul = store.saveUserBullet(bul)
            }
        }
        out = BcSelection.apply(com.longrange.dragcurve.exchange.AmmoCopy.confirmed(out).copy(bulletId = bul.id, zeroConfirmed = true,
            recipe = out.recipe?.let { it.copy(cbtoComparator = it.cbtoComparator.trim(), shoulderComparator = it.shoulderComparator.trim()) }?.takeIf { !it.isEmpty }), bul, st.src, st.editModel, finalRows)
        val before = store.loads(null).firstOrNull { it.id == out.id }?.bulletId
        store.saveLoad(out)
        if (before != null && before != out.bulletId) store.dropReplacedLibraryBullet(before)
        val (selR, selL) = store.selection()
        if (selR == out.rifleId && (selL == null || st.isNew)) store.saveSelection(out.rifleId, out.id)
        st.initial = st.snapshot()
        AppState.changed()
        AppState.back()
    }

    fun pickedBullet(nb: com.longrange.dragcurve.model.Bullet) {
        val before = st.bullet
        st.bullet = nb; st.bulletIsNew = false
        st.load = com.longrange.dragcurve.exchange.FactoryAmmo.withBoxSpeed(st.load.copy(bulletId = nb.id), nb, st.isNew)
        st.load = st.load.copy(name = BulletSearch.nameAfterPick(st.load.name, before, nb))
        st.resetDrag(BcSelection.default(nb))
    }

    val firearmCartridge = com.longrange.dragcurve.exchange.FactoryAmmo.firearmCartridge(store.rifles().firstOrNull { it.id == st.load.rifleId })

    fun chooseFactoryAmmo() = AppState.open(ScreenId.BULLET_LIBRARY, "factory" to "true", "pick" to "true", "cartridge" to firearmCartridge) { res ->
        res?.let { store.bullet(it) }?.let { pickedBullet(it) }
    }

    fun changeBullet() = AppState.open(ScreenId.BULLET_LIBRARY, "unified" to "true") { res ->
        if (res == "manual") st.enterOwnBc()
        else if (res == "factory") chooseFactoryAmmo()
        else res?.let { store.bullet(it) }?.let { pickedBullet(it) }
    }

    fun chooseSource(g: BulletGroups.Group) {
        val labels = g.members.map { "${BulletSearch.sourceLabel(it)}: ${BulletGroups.dataKind(it)}" }
        AppState.choose("Data for ${BulletSearch.title(st.bullet)}", labels, g.members.indexOfFirst { it.id == st.bullet.id }) { i ->
            val pick = g.members[i]
            BulletSources.setPreferred(g.key, pick.id)
            if (pick.id != st.bullet.id) st.useBullet(pick, keepDrag = false)
        }
    }

    GearFrame(if (st.isNew) "Add Ammo" else "Edit Ammo", onBack = { leaveEditor(st.snapshot() != st.initial) },
        actions = { ToolbarText("Save") { save() } }) {
        Header("Name")
        Group { TextRow(null, l.name, { v -> st.load = st.load.copy(name = v) }, first = true, hint = "Ammo Name") }

        val factoryAmmo = remember(rev) { com.longrange.dragcurve.exchange.FactoryAmmo.only(store.libraryBullets() + store.userBullets()) }
        val factory = com.longrange.dragcurve.exchange.FactoryAmmo.isFactoryAmmo(b)
        val blank = st.bulletIsNew && b.name.isBlank()
        val offerFactory = !factory && factoryAmmo.isNotEmpty() && (st.isNew || com.longrange.dragcurve.exchange.FactoryAmmo.cartridgeFor(factoryAmmo, firearmCartridge) != null)
        Header(when { factory -> "Factory ammo"; blank && offerFactory -> "Factory ammo or a bullet"; else -> "Bullet" })
        Group {
            if (factory) {
                val settings = AppState.settings
                NavRow("Factory ammo", BulletSearch.title(b), first = true, sub = listOfNotNull(b.caliber.takeIf { it.isNotBlank() },
                    com.longrange.dragcurve.exchange.FactoryAmmo.boxFps(b)?.let { "box speed " + Num.trim(com.longrange.dragcurve.ui.calc.Units.toDisplay(Quantity.VELOCITY, it, settings), 0) + " " +
                        com.longrange.dragcurve.ui.calc.Units.label(Quantity.VELOCITY, settings) })
                    .joinToString(" · ") + ". Tap to choose other factory ammo") { chooseFactoryAmmo() }
                NavRow("Use a bullet instead", sub = "For handloads, or a bullet of your own") { changeBullet() }
            } else if (offerFactory) {
                NavRow("Factory ammo", if (blank) "Choose" else "", first = true,
                    sub = if (blank) "Ammo you buy: its bullet, BC and box speed fill in" else "Use factory ammo instead of this bullet") { chooseFactoryAmmo() }
            }
            if (!factory) NavRow("Bullet", if (blank) "My own BC" else BulletSearch.title(b), first = !offerFactory,
                sub = when {
                    st.isLibrary -> BulletSearch.sourceLabel(b) + ". Tap to search for another bullet"
                    b.category == EmpiricalLink.EP_BULLET_CATEGORY -> "made from Empirical's single BC. Tap to swap for a library bullet"
                    st.bulletIsNew && b.name.isBlank() -> "Enter the BC below, or tap to search the bullet library and your bullets"
                    else -> "My bullet. Tap to search for another bullet"
                }) { changeBullet() }
            val newer = remember(rev, b.replacedBy) { b.replacedBy.takeIf { it.isNotEmpty() }?.let { store.bullet(it) } }
            if (newer != null) NavRow("Newer data for this bullet", "Use it", sub = "The library was updated: ${BulletGroups.change(b, newer)}. " +
                "This ammo keeps the data it was set up with until you switch. Check your dope after switching.") { st.useBullet(newer, keepDrag = true) }
            val group = remember(rev, b.id, st.bulletIsNew) {
                if (st.bulletIsNew) null
                else BulletGroups.group(store.userBullets() + store.libraryBullets()).firstOrNull { g -> g.members.size > 1 && g.members.any { it.id == b.id } }
            }
            if (group != null) NavRow("Data source", BulletSearch.sourceLabel(b), sub = BulletGroups.dataKind(b).replaceFirstChar { it.uppercase() } +
                ". Also in ${group.others.size} other source${if (group.others.size == 1) "" else "s"}: tap to choose") { chooseSource(group) }
            if (st.isLibrary) {
                InfoRow("Diameter", Num.trim(b.diameterIn, 3) + " in")
                InfoRow("Weight", Num.trim(b.weightGr, 1) + " gr")
                InfoRow("Length", b.lengthIn?.let { Num.trim(it, 3) + " in" } ?: "estimated")
            } else {
                NumberRow("Bullet Diameter", Quantity.BULLET_LENGTH, b.diameterIn, { v -> if (v != null && v > 0) st.bullet = st.bullet.copy(diameterIn = v) })
                NumberRow("Bullet Weight", Quantity.WEIGHT, b.weightGr, { v -> if (v != null && v > 0) st.bullet = st.bullet.copy(weightGr = v) })
                NumberRow("Bullet Length", Quantity.BULLET_LENGTH, b.lengthIn, { v -> st.bullet = st.bullet.copy(lengthIn = v?.takeIf { it > 0 }) },
                    hint = "optional", sub = "for stability / spin drift")
                NumberRow("Nose Length", Quantity.BULLET_LENGTH, b.noseLengthIn, { v -> st.bullet = st.bullet.copy(noseLengthIn = v?.takeIf { it > 0 }) },
                    hint = "optional", sub = "for reference; not used in the calculation")
            }
        }

        Header("Speed and drag")
        Group {
            NumberRow("Muzzle Velocity", Quantity.VELOCITY, l.muzzleVelocityFps.takeIf { it > 0 },
                { v -> if (v != null && v > 0) st.load = st.load.copy(muzzleVelocityFps = v, muzzleVelocitySource = "") },
                first = true, hint = "needed",
                sub = when {
                    LoadFlags.mvNeeded(l) -> "Needed: enter the bullet speed leaving the barrel (chronograph or ammo box)"
                    l.muzzleVelocitySource.isNotBlank() -> "From " + l.muzzleVelocitySource
                    else -> "Bullet speed leaving the barrel (chronograph or ammo box)"
                })
            val choices = BcSelection.choices(b)
            ChoiceRow("Drag data", choices.map { it.label }, choices.indexOf(st.src).coerceAtLeast(0), { i ->
                val s = choices[i]
                if (s == DragSource.CUSTOM && st.src != DragSource.CUSTOM) {
                    st.editModel = (if (st.src == DragSource.BULLET) st.bullet.dragModel else DragModel.G7).takeIf { it != DragModel.CUSTOM } ?: DragModel.G7
                    st.setRows(if (st.src == DragSource.CURVE || st.src == DragSource.AUTO) st.bullet.bcPoints else st.shownRows(st.src))
                    st.src = s
                } else st.resetDrag(s)
            })
            if (st.rowsEditable) {
                val ms = listOf(DragModel.G1, DragModel.G7, DragModel.RA4)
                ChoiceRow("Drag Model", ms.map { if (it == DragModel.RA4) "RA4 (rimfire)" else it.name }, ms.indexOf(st.editModel).takeIf { it >= 0 } ?: 1, { i ->
                    st.editModel = ms[i]
                })
            }
            NumberRow("Drag Scale Factor", Quantity.PLAIN, l.dragScaleFactor, { v -> if (v != null && v > 0) st.load = st.load.copy(dragScaleFactor = v) },
                decimals = 4, sub = "1.0 = as measured. Calibrate can set this for you")
            TnfRow(st)
        }

        when {
            st.rowsEditable -> {
                Header("Ballistic Coefficient")
                Group { CustomRow(first = true) { BcRowsEditor(st.rows) } }
                Note(BC_HINT)
            }
            st.src == DragSource.CURVE && b.dragCurve.size >= 2 -> {
                Header("Measured Drag Curve")
                Group { DragCurveRows(b.dragCurve) }
                Note(BcSelection.curveNote(b))
            }
            st.src == DragSource.AUTO -> {
                Header("Seasonal BC rows")
                Group {
                    var first = true
                    listOf("cold", "mild", "hot").forEach { s ->
                        b.seasonalBcPoints[s]?.takeIf { it.isNotEmpty() }?.let {
                            MultiInfoRow(s.replaceFirstChar { c -> c.uppercase() } + " (G7)", bcRowsText(it, settings), first = first)
                            first = false
                        }
                    }
                }
                Note("Picked at calculation time from the shooting temperature: cold below 30°F, hot above 90°F, mild in between.")
            }
            else -> {
                Header("Ballistic Coefficient")
                Group { MultiInfoRow("G7 rows", bcRowsText(st.shownRows(st.src), settings), first = true) }
            }
        }

        Header("Ammo temperature (optional)")
        Group {
            ChoiceRow(TempMode.LABEL, TempMode.entries.map { it.label }, st.tempMode.ordinal, { i ->
                st.tempMode = TempMode.entries[i]
                if (st.tempMode == TempMode.TABLE && st.temps.isEmpty()) st.addTemp()
            }, first = true, sub = TempMode.PICK_ONE)
            if (st.tempMode != TempMode.NONE) NumberRow("Powder Temperature", Quantity.TEMPERATURE, l.powderTempF, { v -> if (v != null) st.load = st.load.copy(powderTempF = v) },
                signed = true, sub = "The ammo's temperature when the muzzle velocity above was measured")
            if (st.tempMode == TempMode.PER_DEGREE) NumberRow("Speed change per degree", Quantity.VEL_PER_DEG, l.velocityPerDegFps.takeIf { it != 0.0 },
                { v -> st.load = st.load.copy(velocityPerDegFps = v ?: 0.0) }, signed = true, hint = "0")
        }
        if (st.tempMode == TempMode.TABLE) TempRowsSection(st)
        Note(if (st.tempMode == TempMode.TABLE) st.tempMode.note + "\n\n" + TempMode.ZERO_ROWS_NOTE else st.tempMode.note)

        Header("Zero (sight-in)")
        LoadFlags.zeroNote(l)?.let { Note(it) }
        Group {
            NumberRow("Zero Range", Quantity.DISTANCE, l.zeroRangeYd, { v -> if (v != null && v > 0) st.load = st.load.copy(zeroRangeYd = v) },
                first = true, sub = "The distance the firearm is sighted in at")
            NumberRow("Zero Height", Quantity.LENGTH, l.zeroHeightIn, { v -> st.load = st.load.copy(zeroHeightIn = v ?: 0.0) }, signed = true, sub = "+ impact above aim")
            NumberRow("Zero Offset", Quantity.LENGTH, l.zeroOffsetIn, { v -> st.load = st.load.copy(zeroOffsetIn = v ?: 0.0) }, signed = true, sub = "+ impact right of aim")
            SwitchRow(ZeroWeatherText.SWITCH, l.zeroAtmosphere != null, { on ->
                st.load = st.load.copy(zeroAtmosphere = if (on) (st.load.zeroAtmosphere ?: store.lastShot().atmosphere) else null)
            }, sub = ZeroWeatherText.SUB)
            val za = l.zeroAtmosphere
            if (za != null) {
                NumberRow("Altitude", Quantity.ALTITUDE, za.altitudeFt, { v -> if (v != null && v > -2000 && v < 30000) st.zeroAtmo { copy(altitudeFt = v) } }, signed = true)
                NumberRow("Pressure", Quantity.PRESSURE, za.pressureInHg, { v -> if (v != null && v > 10 && v < 35) st.zeroAtmo { copy(pressureInHg = v) } })
                SwitchRow("Pressure was measured here", za.pressureIsAbsolute, { c -> st.zeroAtmo { copy(pressureIsAbsolute = c) } },
                    sub = "On: station (absolute) pressure. Off: sea-level pressure from a forecast")
                NumberRow("Temperature", Quantity.TEMPERATURE, za.temperatureF, { v -> if (v != null && v > -80 && v < 160) st.zeroAtmo { copy(temperatureF = v) } }, signed = true)
                NumberRow("Humidity", Quantity.HUMIDITY, za.humidityPct, { v -> if (v != null && v in 0.0..100.0) st.zeroAtmo { copy(humidityPct = v) } })
            }
        }

        RecipeSection(st, rev)

        Header("Notes")
        Group { TextRow(null, l.notes, { v -> st.load = st.load.copy(notes = v) }, first = true, hint = "Notes", multiline = true) }
        if (isEmpirical(l.externalRef)) Note("Linked to Empirical Precision. A refresh from the backup may overwrite edits to the name, notes, muzzle velocity and recipe.")
        EndSpace()
    }
}

const val BC_HINT = "Enter the ballistic coefficient (BC) from the bullet box. If the maker lists several BCs, add a row for each with the lowest " +
    "speed it applies to. One row must have a lowest speed of 0."

/** One card per extra temperature: its speed, and where the zero hit at that temperature (optional). */
@Composable
private fun TempRowsSection(st: LoadDraft) {
    st.temps.forEach { item ->
        key(item.key) {
            val d = item.d
            Group {
                NumberRow("Temperature", Quantity.TEMPERATURE, d.tempF, { v -> st.setTemp(item) { copy(tempF = v) } }, first = true, signed = true, hint = "needed")
                NumberRow("Muzzle Velocity", Quantity.VELOCITY, d.mvFps, { v -> st.setTemp(item) { copy(mvFps = v) } }, hint = "needed",
                    sub = "Measured at this temperature")
                NumberRow("Zero Height", Quantity.LENGTH, d.zeroHeightIn, { v -> st.setTemp(item) { copy(zeroHeightIn = v) } }, signed = true, hint = "optional",
                    sub = "+ impact above aim at the zero, at this temperature")
                NumberRow("Zero Offset", Quantity.LENGTH, d.zeroOffsetIn, { v -> st.setTemp(item) { copy(zeroOffsetIn = v) } }, signed = true, hint = "optional",
                    sub = "+ impact right of aim at the zero, at this temperature")
                NavRow("Remove this temperature") { st.temps.removeAll { it.key == item.key } }
            }
        }
    }
    OutlineButton(if (st.temps.isEmpty()) "Add a speed at another temperature" else "Add another temperature",
        enabled = st.temps.size < TempSpeeds.MAX_ROWS) { st.addTemp() }
}

@Composable
private fun TnfRow(st: LoadDraft) {
    val f = st.draftFlight()
    var settled by remember { mutableStateOf<Pair<Load, Bullet>?>(null) }
    LaunchedEffect(f) { delay(700); settled = f }
    @Suppress("UNUSED_VARIABLE") val ready = AmmoTnf.ready
    val v = if (f != null && settled == f) AmmoTnf.get(f.first, f.second) else null
    InfoRow("TNF", when { f == null -> "—"; v == null -> "…"; else -> Num.fixed(v.tnf, 0) },
        sub = if (v != null) AmmoTnf.detail(v) else if (f == null) "Muzzle velocity × G7 BC: enter both to see it" else "Muzzle velocity × G7 BC")
}

@Composable
private fun RecipeSection(st: LoadDraft, rev: Int) {
    val store = AppState.store
    val catalog = remember(rev) { EpCatalog.fromJson(store.empiricalCatalog()).plus(EpCatalog.fromJson(store.componentCatalog())) }
    val others = remember(rev) { store.loads(null).mapNotNull { it.recipe } }
    val ctg = st.load.externalIds[Ep.KEY_CARTRIDGE]
    val brass = catalog.brass.filter { it.parent.isEmpty() || ctg == null || it.parent == ctg }
        .groupBy { it.name }.map { (name, l) -> if (l.size == 1) l[0] else EpCatalog.Entry(name, "") }
    val rc = st.load.recipe ?: Recipe()
    Foldable("Reloading recipe", RecipeText.summary(st.load.recipe), st.recipeOpen, { open -> st.recipeOpen = open }) {
        PickRow(st, "Powder", rc.powder, catalog.powders, others.map { it.powder }, Ep.KEY_POWDER) { copy(powder = it) }
        NumberRow("Charge Weight", Quantity.WEIGHT, rc.chargeGr, { v -> st.setRecipe { copy(chargeGr = v?.takeIf { it > 0 }) } }, decimals = 2, hint = "optional")
        PickRow(st, "Primer", rc.primer, catalog.primers, others.map { it.primer }, Ep.KEY_PRIMER) { copy(primer = it) }
        PickRow(st, "Case (brass)", rc.brass, brass, others.map { it.brass }, Ep.KEY_BRASS) { copy(brass = it) }
        NumberRow("Times Fired", Quantity.PLAIN, rc.firings?.toDouble(), { v -> st.setRecipe { copy(firings = v?.takeIf { it >= 0 }?.toInt()) } }, decimals = 0, hint = "optional")
        PickRow(st, "Bullet (as loaded)", rc.bullet, catalog.bullets, others.map { it.bullet }, Ep.KEY_BULLET,
            sub = "The bullet in your reloading record. Drag comes from the Bullet chosen at the top") { copy(bullet = it) }
        PickRow(st, "Cartridge", rc.cartridge, catalog.cartridges, others.map { it.cartridge }, Ep.KEY_CARTRIDGE) { copy(cartridge = it) }
        NumberRow("Overall Length (COAL)", Quantity.BULLET_LENGTH, rc.coalIn, { v -> st.setRecipe { copy(coalIn = v?.takeIf { it > 0 }) } }, decimals = 4, hint = "optional")
        NumberRow("Base to Ogive (CBTO)", Quantity.BULLET_LENGTH, rc.cbtoIn, { v -> st.setRecipe { copy(cbtoIn = v?.takeIf { it > 0 }) } }, decimals = 4, hint = "optional")
        TextRow("CBTO Comparator", rc.cbtoComparator, { v -> st.setRecipe { copy(cbtoComparator = v) } }, hint = "optional, e.g. 0.264 insert")
        NumberRow("Shoulder Bump", Quantity.BULLET_LENGTH, rc.shoulderBumpIn, { v -> st.setRecipe { copy(shoulderBumpIn = v) } }, decimals = 4, hint = "optional")
        TextRow("Shoulder Comparator", rc.shoulderComparator, { v -> st.setRecipe { copy(shoulderComparator = v) } }, hint = "optional")
    }
    Note("Optional, for hand-loaded ammo. It is kept with the ammo and goes to and from Empirical Precision; it does not change the ballistic solution.")
}

@Composable
private fun PickRow(
    st: LoadDraft, label: String, value: String, known: List<EpCatalog.Entry>, used: List<String>, key: String,
    sub: String? = null, set: Recipe.(String) -> Recipe,
) {
    val names = remember(known, used) { (known.map { it.name } + used.filter { it.isNotBlank() }).distinct() }
    fun apply(name: String) {
        val id = known.firstOrNull { it.name == name }?.id?.takeIf { it.isNotEmpty() }
        st.setRecipe { set(name) }
        st.load = st.load.copy(externalIds = if (id != null) st.load.externalIds + (key to id) else st.load.externalIds - key)
    }
    fun type() = AppState.input(label, label, value) { apply(it.trim()) }
    NavRow(label, value.ifBlank { "—" }, sub = sub) {
        if (names.isEmpty()) { type(); return@NavRow }
        if (names.size > 15) { searchPickDialog(label, names, ::apply, ::type, if (value.isNotBlank()) ({ apply("") }) else null); return@NavRow }
        val items = names + listOf("Type it in…") + (if (value.isNotBlank()) listOf("Clear") else emptyList())
        AppState.choose(label, items) { i ->
            when {
                i < names.size -> apply(names[i])
                i == names.size -> type()
                else -> apply("")
            }
        }
    }
}
