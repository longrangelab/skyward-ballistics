package com.longrange.dragcurve.engine

import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.CdPoint
import com.longrange.dragcurve.model.DragModel
import com.longrange.dragcurve.ui.calc.Num

/**
 * Catches drag data no real bullet could have, so a broken curve or BC is never flown or offered as
 * "the most accurate drag model". The limits were set against Empirical Precision's 2,400 bullets and
 * Skyward's own library: every real measured curve and BC passes, and fits pushed past their data fail.
 */
object DragCheck {
    /** Highest Cd any bullet reaches (flat-nosed and wadcutter bullets peak near 1). */
    const val MAX_CD = 1.5
    /** Largest change of form factor against G7 across one curve (real ones stay under 6). */
    const val MAX_SPREAD = 8.0
    /** Largest change of form factor against G7 between neighbouring points (real ones stay under 4.5). */
    const val MAX_STEP = 5.0
    /** Largest ratio between a bullet's own velocity-banded BC rows (real ones stay under 2). */
    const val MAX_ROW_RATIO = 2.5

    private fun n(v: Double) = Num.trim(v, 2)
    private fun mach(v: Double) = "Mach ${Num.trim(v, 2)}"

    /** Why this Cd curve can't be a real bullet's, or null when it looks physical. */
    fun curve(curve: List<CdPoint>): String? {
        if (curve.size < 2) return null
        val pts = curve.sortedBy { it.mach }
        pts.firstOrNull { !it.cd.isFinite() || !it.mach.isFinite() || it.cd <= 0 || it.mach < 0 }?.let {
            return "It has a drag of ${n(it.cd)} at ${mach(it.mach)}, and drag can't be zero or less."
        }
        pts.maxByOrNull { it.cd }!!.takeIf { it.cd > MAX_CD }?.let {
            return "Its drag reaches ${n(it.cd)} at ${mach(it.mach)}, far above any bullet's (about 0.1 to 1)."
        }
        val i7 = pts.map { it.cd / DragTables.lookup(DragTables.G7, it.mach) }
        for (k in 0 until pts.size - 1) {
            val r = maxOf(i7[k], i7[k + 1]) / minOf(i7[k], i7[k + 1])
            if (r > MAX_STEP) return "Its drag jumps from ${n(pts[k].cd)} to ${n(pts[k + 1].cd)} between ${mach(pts[k].mach)} and " +
                "${Num.trim(pts[k + 1].mach, 2)}, which no bullet does."
        }
        if (i7.max() / i7.min() > MAX_SPREAD) return "Its shape changes far more across Mach than any bullet's does."
        return null
    }

    /** The plausible form-factor range (SD / BC) for a BC of this model, wide enough for wadcutters and VLDs. */
    private fun formRange(model: DragModel): ClosedFloatingPointRange<Double>? = when (model) {
        DragModel.G7 -> 0.5..10.0
        DragModel.G1 -> 0.25..5.0
        DragModel.RA4 -> 0.4..5.0
        DragModel.CUSTOM -> null
    }

    /** Why these BC rows can't be a real bullet's, or null when they look physical. */
    fun bcRows(model: DragModel, rows: List<BcPoint>, weightGr: Double, diameterIn: Double): String? {
        val bcs = rows.map { it.bc }.filter { it > 0 }
        if (bcs.isEmpty()) return null
        val range = formRange(model)
        if (range != null && weightGr > 0 && diameterIn > 0) {
            val sd = DragTables.sd(weightGr, diameterIn)
            bcs.firstOrNull { sd / it !in range }?.let {
                return "A ${model.name} BC of ${Num.trim(it, 3)} isn't possible for a ${Num.trim(weightGr, 1)} gr, ${Num.trim(diameterIn, 3)} in bullet."
            }
        }
        if (bcs.size > 1 && bcs.max() / bcs.min() > MAX_ROW_RATIO) {
            return "Its BC rows run from ${Num.trim(bcs.min(), 3)} to ${Num.trim(bcs.max(), 3)}; a bullet's BC doesn't change that much with speed."
        }
        return null
    }

    data class Result(val curve: String?, val rows: String?) {
        val ok: Boolean get() = curve == null && rows == null
    }

    fun bullet(b: Bullet): Result {
        val rowsModel = b.dragModel.takeIf { it != DragModel.CUSTOM } ?: DragModel.G7
        val all = listOf(b.bcPoints) + b.seasonalBcPoints.values
        return Result(curve(b.dragCurve), all.firstNotNullOfOrNull { bcRows(rowsModel, it, b.weightGr, b.diameterIn) })
    }

    /** The curve this bullet can safely fly, or an empty list when its curve fails [curve]. */
    fun usableCurve(b: Bullet): List<CdPoint> = if (curve(b.dragCurve) == null) b.dragCurve else emptyList()

    /**
     * Drops drag data that can't be real from bullets coming in (a file, a library or a sync partner's copy):
     * a broken curve goes and the bullet flies on its BC rows; a bullet left with nothing to fly is left out,
     * unless ammo coming in with it uses it ([keep]): then it stays, with no BC, for the user to fill in.
     */
    fun clean(bullets: List<Bullet>, keep: Set<String> = emptySet()): Pair<List<Bullet>, List<String>> {
        val out = ArrayList<Bullet>(bullets.size)
        val msgs = ArrayList<String>()
        for (b in bullets) {
            val r = bullet(b)
            if (r.ok) { out += b; continue }
            val name = listOf(b.maker, b.name).filter { it.isNotBlank() }.joinToString(" ")
            val curveGone = r.curve != null && b.dragCurve.size >= 2
            val rowsGone = r.rows != null
            var c = b
            if (curveGone) c = c.copy(dragCurve = emptyList(), dragModel = if (c.dragModel == DragModel.CUSTOM) DragModel.G7 else c.dragModel)
            if (rowsGone) c = c.copy(bcPoints = emptyList(), seasonalBcPoints = emptyMap())
            val usable = c.bcPoints.any { it.bc > 0 } || c.dragCurve.size >= 2
            val why = listOfNotNull(r.curve?.let { "drag curve: $it" }, r.rows?.let { "BC: $it" }).joinToString(" ")
            if (!usable && b.id !in keep) { msgs += "Bullet '$name' left out: its drag data can't be right ($why)"; continue }
            if (!usable) { msgs += "Bullet '$name': its drag data can't be right, so it has no BC until you enter one ($why)"; out += c; continue }
            msgs += "Bullet '$name': " + when {
                curveGone && rowsGone -> "drag curve and BC rows left out, because they can't be right"
                curveGone -> "drag curve left out, because it can't be right; it flies on its BC rows"
                else -> "BC rows left out, because they can't be right; it flies on its drag curve"
            } + " ($why)"
            out += c
        }
        return out to msgs
    }
}
