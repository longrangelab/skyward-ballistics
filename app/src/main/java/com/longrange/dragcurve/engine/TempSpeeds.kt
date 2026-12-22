package com.longrange.dragcurve.engine

import com.longrange.dragcurve.model.Load
import kotlin.math.abs

/**
 * An ammo's speed (and, optionally, zero) at different ammo temperatures.
 *
 * The ammo's main muzzle velocity at its powder temperature is always the first row; [Load.tempSpeeds] adds more.
 * With no extra rows, the speed changes by [Load.velocityPerDegFps] per degree, as before.
 * With extra rows, the speed is read off the table: straight lines between rows, and outside the coldest and
 * hottest rows the trend from coldest to hottest carries on. The per-degree number is then not used.
 *
 * Zero shifts are read the same way between rows that have them, but are not carried on past the coldest or
 * hottest one: the nearest one is used. The main zero counts as a row at the temperature it was shot in
 * (the zero weather, or the powder temperature when there is none).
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

    fun zeroTempF(load: Load): Double = load.zeroAtmosphere?.temperatureF ?: load.powderTempF

    /** The main zero plus every row with a zero measured at its temperature, coldest first. */
    fun zeroRows(load: Load): List<ZeroRow> {
        val main = ZeroRow(zeroTempF(load), load.zeroHeightIn, load.zeroOffsetIn)
        val extra = load.tempSpeeds.filter { it.zeroHeightIn != null || it.zeroOffsetIn != null }
            .map { ZeroRow(it.tempF, it.zeroHeightIn ?: load.zeroHeightIn, it.zeroOffsetIn ?: load.zeroOffsetIn) }
        return (listOf(main) + extra).distinctBy { Math.round(it.tempF * 10) }.sortedBy { it.tempF }
    }

    fun muzzleVelocity(load: Load, tempF: Double): Double {
        val r = rows(load)
        if (!hasTable(load) || r.size < 2) return load.muzzleVelocityFps + load.velocityPerDegFps * (tempF - load.powderTempF)
        return along(r.map { it.tempF }, r.map { it.mvFps }, tempF, extend = true)
    }

    /** The table's overall speed change per degree (coldest to hottest row), or null without a table. */
    fun perDegree(load: Load): Double? {
        val r = rows(load)
        if (!hasTable(load) || r.size < 2) return null
        return (r.last().mvFps - r.first().mvFps) / (r.last().tempF - r.first().tempF)
    }

    /** The ammo with the zero numbers that apply when shooting at [tempF]. */
    fun zeroFor(load: Load, tempF: Double): Load {
        val z = zeroRows(load)
        if (z.size < 2) return load
        val t = z.map { it.tempF }
        return load.copy(zeroHeightIn = along(t, z.map { it.heightIn }, tempF, extend = false),
            zeroOffsetIn = along(t, z.map { it.offsetIn }, tempF, extend = false))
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

    private fun along(xs: List<Double>, ys: List<Double>, x: Double, extend: Boolean): Double {
        val n = xs.size
        if (n == 1) return ys[0]
        if (x <= xs[0] || x >= xs[n - 1]) {
            val end = if (x <= xs[0]) 0 else n - 1
            if (!extend) return ys[end]
            val slope = (ys[n - 1] - ys[0]) / (xs[n - 1] - xs[0])
            return ys[end] + slope * (x - xs[end])
        }
        val i = (0 until n - 1).first { x < xs[it + 1] }
        return ys[i] + (ys[i + 1] - ys[i]) * (x - xs[i]) / (xs[i + 1] - xs[i])
    }
}
