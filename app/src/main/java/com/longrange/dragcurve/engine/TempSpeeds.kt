package com.longrange.dragcurve.engine

import com.longrange.dragcurve.model.Load
import kotlin.math.abs

/**
 * An ammo's speed (and, optionally, zero) at different ammo temperatures.
 *
 * An ammo's speed follows temperature in one way only (the ammo screens make you pick):
 * - not at all (no table and a change per degree of 0): the muzzle velocity is used at every temperature;
 * - a change per degree, [Load.velocityPerDegFps], from the powder temperature;
 * - a table, [Load.tempSpeeds]: the main muzzle velocity at its powder temperature is the first row, straight lines
 *   between rows, and colder or hotter than every row the coldest or hottest row's speed is used (it stops there).
 *   The per-degree number is then not used.
 *
 * Zero shifts are read the same way between rows that have them, also held at the coldest or hottest one.
 * The main zero counts as a row at the powder temperature. The zero day's weather is a note only: the solver
 * takes the zero as true in today's weather at today's speed.
 */
object TempSpeeds {
    const val MIN_TEMP_F = -60.0
    const val MAX_TEMP_F = 160.0
    const val MAX_ROWS = 30

    data class Row(val tempF: Double, val mvFps: Double)
    data class ZeroRow(val tempF: Double, val heightIn: Double, val offsetIn: Double)

    fun hasTable(load: Load) = load.tempSpeeds.isNotEmpty()

    /** Every speed row, the main one included, coldest first. */
    fun rows(load: Load): List<Row> =
        (listOf(Row(load.powderTempF, load.muzzleVelocityFps)) + load.tempSpeeds.map { Row(it.tempF, it.mvFps) })
            .distinctBy { Math.round(it.tempF * 10) }
            .sortedBy { it.tempF }

    /** The main zero plus every row with a zero measured at its temperature, coldest first. */
    fun zeroRows(load: Load): List<ZeroRow> {
        val main = ZeroRow(load.powderTempF, load.zeroHeightIn, load.zeroOffsetIn)
        val extra = load.tempSpeeds.filter { it.zeroHeightIn != null || it.zeroOffsetIn != null }
            .map { ZeroRow(it.tempF, it.zeroHeightIn ?: load.zeroHeightIn, it.zeroOffsetIn ?: load.zeroOffsetIn) }
        return (listOf(main) + extra).distinctBy { Math.round(it.tempF * 10) }.sortedBy { it.tempF }
    }

    fun muzzleVelocity(load: Load, tempF: Double): Double {
        val r = rows(load)
        if (!hasTable(load) || r.size < 2) return load.muzzleVelocityFps + load.velocityPerDegFps * (tempF - load.powderTempF)
        return along(r.map { it.tempF }, r.map { it.mvFps }, tempF)
    }

    /** The table's overall speed change per degree (coldest to hottest row), or null without a table. */
    fun perDegree(load: Load): Double? {
        val r = rows(load)
        if (!hasTable(load) || r.size < 2) return null
        return (r.last().mvFps - r.first().mvFps) / (r.last().tempF - r.first().tempF)
    }

    /** The ammo with the zero numbers that apply when shooting at [tempF]. Height and offset interpolate independently across rows that supply each. */
    fun zeroFor(load: Load, tempF: Double): Load {
        val hRows = (listOf(load.powderTempF to load.zeroHeightIn) +
            load.tempSpeeds.mapNotNull { r -> r.zeroHeightIn?.let { r.tempF to it } })
            .distinctBy { Math.round(it.first * 10) }.sortedBy { it.first }
        val oRows = (listOf(load.powderTempF to load.zeroOffsetIn) +
            load.tempSpeeds.mapNotNull { r -> r.zeroOffsetIn?.let { r.tempF to it } })
            .distinctBy { Math.round(it.first * 10) }.sortedBy { it.first }
        if (hRows.size < 2 && oRows.size < 2) return load
        return load.copy(
            zeroHeightIn = along(hRows.map { it.first }, hRows.map { it.second }, tempF),
            zeroOffsetIn = along(oRows.map { it.first }, oRows.map { it.second }, tempF),
        )
    }

    /** Moves every speed in the table, the main one included, by [deltaFps]; keeps the shape of the table. */
    fun shifted(load: Load, deltaFps: Double): Load = load.copy(
        muzzleVelocityFps = load.muzzleVelocityFps + deltaFps,
        tempSpeeds = load.tempSpeeds.map { it.copy(mvFps = it.mvFps + deltaFps) },
    )

    /** The ammo changed so its speed at [tempF] is [mvFps]. */
    fun withSpeedAt(load: Load, tempF: Double, mvFps: Double): Load = shifted(load, mvFps - muzzleVelocity(load, tempF))

    /** A problem with the rows, in words, or null when they're fine. */
    fun problem(load: Load): String? {
        if (load.tempSpeeds.size > MAX_ROWS) return "Use at most $MAX_ROWS temperature rows."
        load.tempSpeeds.forEach { r ->
            if (r.tempF.isNaN() || r.tempF < MIN_TEMP_F || r.tempF > MAX_TEMP_F) return "Each temperature must be between −60 and 160 °F (−51 and 71 °C)."
            if (r.mvFps.isNaN() || r.mvFps < Engine.MIN_MV_FPS || r.mvFps > 6000) return "Each speed must be between 300 and 6000 fps (91 and 1829 m/s)."
            listOfNotNull(r.zeroHeightIn, r.zeroOffsetIn).forEach { z ->
                if (z.isNaN() || abs(z) >= 50) return "Each zero number must be less than 50 in (127 cm)."
            }
        }
        val temps = listOf(load.powderTempF) + load.tempSpeeds.map { it.tempF }
        if (temps.map { Math.round(it * 10) }.toSet().size != temps.size)
            return "Two speeds are at the same temperature (the main speed counts as one, at the powder temperature). Give each its own temperature."
        return null
    }

    /** Straight lines between rows; past the coldest or hottest row, that row's value. */
    private fun along(xs: List<Double>, ys: List<Double>, x: Double): Double {
        val n = xs.size
        if (n == 1) return ys[0]
        if (x <= xs[0]) return ys[0]
        if (x >= xs[n - 1]) return ys[n - 1]
        val i = (0 until n - 1).first { x < xs[it + 1] }
        return ys[i] + (ys[i + 1] - ys[i]) * (x - xs[i]) / (xs[i + 1] - xs[i])
    }
}
