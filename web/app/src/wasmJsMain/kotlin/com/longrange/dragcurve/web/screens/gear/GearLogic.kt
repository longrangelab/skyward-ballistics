package com.longrange.dragcurve.web.screens.gear

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.longrange.dragcurve.analysis.TnfCompare
import com.longrange.dragcurve.exchange.SkywardFormat
import com.longrange.dragcurve.model.BarrelCare
import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.DragModel
import com.longrange.dragcurve.model.ImportReport
import com.longrange.dragcurve.model.Libraries
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.ShotRecord
import com.longrange.dragcurve.ui.calc.BcSelection
import com.longrange.dragcurve.ui.calc.LoadFlags
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.RowDraft
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.Route

@JsFun("(k) => { try { return window.localStorage.getItem(k); } catch (e) { return null; } }")
private external fun lsGet(key: String): String?

@JsFun("(k, v) => { try { window.localStorage.setItem(k, v); } catch (e) {} }")
private external fun lsSet(key: String, value: String)

@JsFun("(k) => { try { window.localStorage.removeItem(k); } catch (e) {} }")
private external fun lsRemove(key: String)

object GearPrefs {
    private const val PREFIX = "skyward."
    fun get(key: String): String? = lsGet(PREFIX + key)
    fun set(key: String, value: String?) = if (value == null) lsRemove(PREFIX + key) else lsSet(PREFIX + key, value)
    fun long(key: String): Long = get(key)?.toLongOrNull() ?: 0L
    fun bool(key: String): Boolean = get(key) == "true"
}

fun newId(prefix: String): String = prefix + "-" + com.longrange.dragcurve.store.newId().substring(0, 13)

object Recents {
    const val MAX = 8
    fun push(list: List<String>, id: String?): List<String> =
        if (id.isNullOrBlank()) list else (listOf(id) + list.filter { it != id }).take(MAX)

    fun order(ids: List<String>, recent: List<String>): List<String> {
        val have = ids.toSet()
        val first = recent.filter { it in have }.distinct()
        return first + ids.filter { it !in first.toSet() }
    }

    fun encode(list: List<String>): String = list.joinToString("\n")
    fun decode(text: String?): List<String> = text.orEmpty().split('\n').filter { it.isNotBlank() }
}

object RecentGear {
    fun rifles(): List<String> = Recents.decode(GearPrefs.get("calc_ui.recentRifles"))
    fun loads(): List<String> = Recents.decode(GearPrefs.get("calc_ui.recentLoads"))

    fun used(rifleId: String?, loadId: String?) {
        val r = Recents.push(rifles(), rifleId); val l = Recents.push(loads(), loadId)
        if (r != rifles()) GearPrefs.set("calc_ui.recentRifles", Recents.encode(r))
        if (l != loads()) GearPrefs.set("calc_ui.recentLoads", Recents.encode(l))
    }
}

object BulletSources {
    private const val KEY = "bullet_sources"
    var rev by mutableStateOf(0)
        private set

    fun preferred(): Map<String, String> = runCatching {
        val o = org.json.JSONObject(GearPrefs.get(KEY) ?: return emptyMap())
        o.keys().asSequence().associateWith { o.optString(it) }.filterValues { it.isNotEmpty() }
    }.getOrDefault(emptyMap())

    fun setPreferred(key: String, bulletId: String) {
        val m = preferred() + (key to bulletId)
        val o = org.json.JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        GearPrefs.set(KEY, o.toString())
        rev++
    }
}

object ShotText {
    fun time(at: Long): String = Browser.localTime(at)

    fun count(n: Int): String {
        val s = kotlin.math.abs(n.toLong()).toString()
        val out = StringBuilder()
        s.forEachIndexed { i, c -> if (i > 0 && (s.length - i) % 3 == 0) out.append(','); out.append(c) }
        return (if (n < 0) "-" else "") + out
    }

    fun summary(all: List<ShotRecord>): String? {
        val list = BarrelCare.rounds(all)
        if (list.isEmpty()) return null
        val last = list.maxByOrNull { it.recordedAt }!!
        return "${count(list.sumOf { it.count })} rounds · last ${signed(last.count)}, ${time(last.recordedAt)}"
    }

    fun signed(n: Int) = (if (n >= 0) "+" else "−") + count(kotlin.math.abs(n))
}

object CleanText {
    fun day(at: Long): String = Browser.localDate(at)

    fun times(n: Int) = if (n == 1) "once" else if (n == 2) "twice" else "${ShotText.count(n)} times"

    fun line(s: BarrelCare.Status): String? {
        if (s.lastCleaned == null && s.every == null) return null
        val since = if (s.lastCleaned == null) "${ShotText.count(s.sinceCleaning)} rounds, no cleaning logged"
            else "${ShotText.count(s.sinceCleaning)} rounds since cleaning"
        return since + when {
            s.due -> " · due for a cleaning"
            s.left != null -> " · ${ShotText.count(s.left!!)} to go"
            else -> ""
        }
    }

    fun status(s: BarrelCare.Status): String? {
        val every = s.every ?: return null
        return if (s.due) "Due for a cleaning. You clean it every ${ShotText.count(every)} rounds."
        else "${ShotText.count(s.left ?: 0)} rounds until the next cleaning (every ${ShotText.count(every)})."
    }

    fun navSub(care: BarrelCare.Status): String {
        val last = care.lastCleaned ?: return "Rounds since cleaning. Log when you clean the barrel"
        return "Rounds since cleaning · cleaned ${day(last.recordedAt)}" + if (care.due) " · due" else ""
    }
}

object ReportText {
    fun short(r: ImportReport): String =
        if (r.summary.isNotBlank()) r.summary else "${r.added} added, ${r.updated} updated" +
            (if (r.renamed > 0) ", ${r.renamed} renamed" else "") +
            (if (r.skipped > 0) ", ${r.skipped} skipped" else "")

    fun long(r: ImportReport): String = buildString {
        append(short(r))
        if (r.messages.isNotEmpty()) { append("\n\n"); r.messages.forEach { append("• ").append(it).append('\n') } }
    }
}

object AmmoTnf {
    data class Value(val tnf: Double, val g7: Double, val equivalent: Boolean)

    private val calc = TnfCompare.Calc()
    private val done = HashMap<Any, Value>()
    private val failed = HashSet<Any>()
    private val pending = HashSet<Any>()
    private val queue = ArrayDeque<() -> Unit>()
    private var running = false

    var ready by mutableStateOf(0)
        private set

    private fun key(l: Load, b: Bullet): Any = Pair(
        b.copy(id = "", name = "", maker = "", notes = "", updatedAt = 0, provenance = null, externalIds = emptyMap(),
            collection = "", category = "", caliber = "", source = "", libraryOrder = null),
        Triple(l.muzzleVelocityFps, Triple(l.dragModelOverride, l.bcPointsOverride, l.bcSeason), l.dragScaleFactor),
    )

    fun get(l: Load, b: Bullet?): Value? {
        if (b == null || LoadFlags.mvNeeded(l)) return null
        val model = l.dragModelOverride ?: b.dragModel
        val rows = l.bcPointsOverride ?: b.bcPoints
        val mv = l.muzzleVelocityFps
        if (model == DragModel.G7 && rows.size == 1 && l.bcSeason == null && l.dragScaleFactor == 1.0)
            return rows[0].bc.takeIf { it > 0 }?.let { Value(mv * it, it, false) }
        if (model == DragModel.CUSTOM && b.dragCurve.size < 2) return null
        if (model != DragModel.CUSTOM && (rows + b.seasonalBcPoints.values.flatten()).none { it.bc > 0 }) return null
        val k = key(l, b)
        done[k]?.let { return it }
        if (k in failed) return null
        if (pending.add(k)) {
            queue.addLast {
                runCatching {
                    calc.g7(b, TnfCompare.load(b, mv).copy(dragModelOverride = l.dragModelOverride, bcPointsOverride = l.bcPointsOverride,
                        bcSeason = l.bcSeason, dragScaleFactor = l.dragScaleFactor), mv)
                }.onSuccess { (bc, eq) -> done[k] = Value(mv * bc, bc, eq) }.onFailure { failed += k }
                pending.remove(k)
            }
            pump()
        }
        return null
    }

    private fun pump() {
        if (running) return
        val job = queue.removeFirstOrNull() ?: return
        running = true
        Browser.later(20) {
            try { job() } finally { running = false; ready++; pump() }
        }
    }

    fun short(v: Value): String = "TNF " + Num.fixed(v.tnf, 0)

    fun detail(v: Value): String = "G7 BC " + Num.fixed(v.g7, 3) +
        (if (v.equivalent) " (the single G7 BC that drifts the same at 1000 yd)" else "") + ". Higher TNF = less wind drift."
}

object UndoDelete {
    fun firearmUnit(rifleId: String): Libraries {
        val store = AppState.store
        return Libraries(
            rifles = store.rifles().filter { it.id == rifleId },
            loads = store.loads(rifleId),
            cards = store.targetCards(rifleId = rifleId),
            shots = store.shotRecords(rifleId),
        )
    }

    fun ammoUnit(loadId: String): Libraries {
        val store = AppState.store
        return Libraries(loads = store.loads(null).filter { it.id == loadId }, cards = store.targetCards(loadId = loadId))
    }

    fun deleteFirearm(rifleId: String) {
        val store = AppState.store
        val unit = firearmUnit(rifleId)
        val name = unit.rifles.firstOrNull()?.name ?: return
        val sel = store.selection()
        store.deleteRifle(rifleId)
        AppState.changed()
        val extra = if (unit.loads.isNotEmpty()) " and its ${unit.loads.size} ammo" else ""
        show("Deleted \"$name\"$extra", unit, sel)
    }

    fun deleteAmmo(loadId: String) {
        val store = AppState.store
        val unit = ammoUnit(loadId)
        val name = unit.loads.firstOrNull()?.name ?: return
        val sel = store.selection()
        store.deleteLoad(loadId)
        AppState.changed()
        show("Deleted \"$name\"", unit, sel)
    }

    fun show(text: String, restore: Libraries, selection: Pair<String?, String?>? = null) =
        AppState.snack(text, "Undo") { undo(restore, selection); AppState.changed() }

    fun undo(restore: Libraries, selection: Pair<String?, String?>?) {
        val store = AppState.store
        store.restoreDeleted(restore)
        if (selection != null) {
            val (r, l) = selection
            val now = store.selection()
            if ((r != null && restore.rifles.any { it.id == r }) || (l != null && restore.loads.any { it.id == l })) {
                store.saveSelection(r ?: now.first, l ?: now.second)
            }
        }
    }
}

class BcRow(val id: Int, bc: Double?, minVelFps: Double?) {
    var bc by mutableStateOf(bc)
    var minVelFps by mutableStateOf(minVelFps)
    fun draft() = RowDraft(bc, minVelFps)

    companion object {
        private var next = 0
        fun of(bc: Double?, minVelFps: Double?) = BcRow(++next, bc, minVelFps)
    }
}

object BcRows {
    fun drafts(rows: List<BcPoint>): List<BcRow> =
        rows.sortedByDescending { it.minVelFps }.map { BcRow.of(it.bc, it.minVelFps) }.ifEmpty { listOf(BcRow.of(null, 0.0)) }

    fun finish(rows: List<BcRow>): Pair<List<BcPoint>?, String?> {
        val filled = rows.map { it.draft() }.filter { it.bc != null || it.minVelFps != null }
        if (filled.any { it.bc == null }) return null to "A BC row has a min velocity but no BC."
        val out = if (filled.size == 1) listOf(BcPoint(filled[0].bc!!, filled[0].minVelFps ?: 0.0))
        else {
            if (filled.any { it.minVelFps == null }) return null to "With several BCs, every row needs a min velocity (one of them 0)."
            filled.map { BcPoint(it.bc!!, it.minVelFps!!) }
        }
        val err = BcSelection.validate(out)
        return if (err != null) null to err else out.sortedByDescending { it.minVelFps } to null
    }

    fun values(rows: List<BcRow>): List<Pair<Double?, Double?>> = rows.map { it.bc to it.minVelFps }
}

object BulletLibraryImport {
    fun hasLibrary(): Boolean = AppState.store.libraryBullets().isNotEmpty()

    fun pickAndImport(after: () -> Unit = {}) {
        Browser.openFile(".json,.txt,application/json,text/plain") { f ->
            if (f == null) return@openFile
            AppState.busy("Importing the bullet library…") {
                try {
                    val libs = SkywardFormat.import(f.text)
                    if (libs.bullets.isEmpty()) throw IllegalArgumentException("This file has no bullets.")
                    val rep = AppState.store.importBulletLibrary(Libraries(bullets = libs.bullets))
                    AppState.changed()
                    val total = AppState.store.libraryBullets().size
                    AppState.alert("Bullet library imported", "$total bullets in the library.\n\n" + ReportText.long(rep))
                } catch (e: Exception) {
                    AppState.alert("Couldn't import the bullet library", e.message ?: e.toString())
                }
                after()
            }
        }
    }
}

private val routeStates = HashMap<Route, Any>()

fun <T : Any> routeState(route: Route, init: () -> T): T {
    val open = AppState.stack.toList()
    routeStates.keys.toList().forEach { r -> if (open.none { it === r }) routeStates.remove(r) }
    @Suppress("UNCHECKED_CAST")
    return routeStates.getOrPut(route) { init() } as T
}

object LocalClock {
    class Fields(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int)

    private const val DAY_MS = 86_400_000L

    private fun daysFromCivil(y0: Int, m: Int, d: Int): Long {
        val y = if (m <= 2) y0 - 1 else y0
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val mp = (m + 9) % 12
        val doy = (153 * mp + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468L
    }

    private fun civilFromDays(z0: Long): Triple<Int, Int, Int> {
        val z = z0 + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = (z - era * 146097).toInt()
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era.toInt() * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        return Triple(if (m <= 2) y + 1 else y, m, d)
    }

    fun fields(ms: Long): Fields {
        val local = ms + Browser.tzOffsetMinutes(ms) * 60_000L
        val days = local.floorDiv(DAY_MS)
        val (y, m, d) = civilFromDays(days)
        val minOfDay = ((local - days * DAY_MS) / 60_000L).toInt()
        return Fields(y, m, d, minOfDay / 60, minOfDay % 60)
    }

    fun toMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long? {
        if (month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59 || year !in 1900..2200) return null
        val asUtc = (daysFromCivil(year, month, day) * 1440L + hour * 60 + minute) * 60_000L
        var ms = asUtc - Browser.tzOffsetMinutes(asUtc) * 60_000L
        ms = asUtc - Browser.tzOffsetMinutes(ms) * 60_000L
        val back = fields(ms)
        return if (back.day == day && back.month == month) ms else null
    }

    fun dateText(f: Fields) = "${f.year}-${two(f.month)}-${two(f.day)}"
    fun timeText(f: Fields) = "${two(f.hour)}:${two(f.minute)}"
    private fun two(n: Int) = n.toString().padStart(2, '0')

    fun parse(date: String, time: String): Long? {
        val d = Regex("^\\s*(\\d{4})-(\\d{1,2})-(\\d{1,2})\\s*$").find(date) ?: return null
        val t = Regex("^\\s*(\\d{1,2})[:.](\\d{2})\\s*([aApP][mM])?\\s*$").find(time) ?: return null
        var h = t.groupValues[1].toInt()
        val ap = t.groupValues[3].lowercase()
        if (ap.isNotEmpty()) {
            if (h !in 1..12) return null
            h = (h % 12) + if (ap == "pm") 12 else 0
        }
        return toMs(d.groupValues[1].toInt(), d.groupValues[2].toInt(), d.groupValues[3].toInt(), h, t.groupValues[2].toInt())
    }
}
