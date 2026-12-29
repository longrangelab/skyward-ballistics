package com.longrange.dragcurve.engine

import com.longrange.dragcurve.model.Atmosphere
import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.model.ShotInputs
import com.longrange.dragcurve.store.JsonCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class EngineFixesTest {
    private val rifle = Rifle(id = "r", name = "Test rifle")
    private val bullet = Bullet(id = "b", name = "140 gr test", diameterIn = 0.264, weightGr = 140.0, lengthIn = 1.4,
        bcPoints = listOf(BcPoint(0.30, 0.0)),
        seasonalBcPoints = mapOf("cold" to listOf(BcPoint(0.25, 0.0)), "mild" to listOf(BcPoint(0.30, 0.0)), "hot" to listOf(BcPoint(0.35, 0.0))))
    private val load = Load(id = "l", rifleId = "r", name = "Test ammo", bulletId = "b", muzzleVelocityFps = 2700.0)

    @Test fun localGravitySurvivesSaveAndLoad() {
        val s = ShotInputs(localGravity = true, latitudeDeg = 45.0)
        assertTrue(JsonCodec.shotInputs(JsonCodec.shotInputs(s)).localGravity)
        assertEquals(false, JsonCodec.shotInputs(JsonCodec.shotInputs(ShotInputs())).localGravity)
    }

    @Test fun secondWindIncludesCantShift() {
        val shot = ShotInputs(distanceYd = 1000.0, cantDeg = 3.0, windSpeed1Mph = 10.0, windSpeed2Mph = 10.0, windAngleDeg = 90.0)
        val row = Engine.solve(rifle, load, bullet, shot).rows.last()
        assertTrue("cant should move the windage", abs(row.windageMil) > 0.1)
        assertEquals(row.windageMil, row.windage2Mil!!, 1e-9)
    }

    @Test fun theZeroDayWeatherIsANoteAndTodaysWeatherPicksTheBc() {
        val coldZero = load.copy(bcSeason = "auto", zeroAtmosphere = Atmosphere(temperatureF = 20.0))
        val mild = Engine.solve(rifle, coldZero, bullet, ShotInputs(atmosphere = Atmosphere(temperatureF = 59.0)))
        val mildNoNote = Engine.solve(rifle, coldZero.copy(zeroAtmosphere = null), bullet, ShotInputs(atmosphere = Atmosphere(temperatureF = 59.0)))
        val hot = Engine.solve(rifle, coldZero, bullet, ShotInputs(atmosphere = Atmosphere(temperatureF = 95.0)))
        assertEquals(mildNoNote.zeroAngleMil, mild.zeroAngleMil, 1e-12)
        // today's weather picks today's BC for the shot
        assertNotEquals(mild.rows.last().comeUpMil, hot.rows.last().comeUpMil, 1e-6)
    }

    @Test fun bcBandsFollowAirSpeed() {
        val banded = Drag(com.longrange.dragcurve.model.DragModel.G7, listOf(BcPoint(0.30, 2000.0), BcPoint(0.20, 0.0)),
            emptyList(), 140.0, 0.264, 1.0)
        val sos = 340.0
        // 2010 fps through the air is in the upper band whatever the ground speed is
        val k = banded.k(1.2, 2010 * FT, sos)
        val upper = Drag(com.longrange.dragcurve.model.DragModel.G7, listOf(BcPoint(0.30, 0.0)), emptyList(), 140.0, 0.264, 1.0)
        assertEquals(upper.k(1.2, 2010 * FT, sos), k, 1e-12)
    }
}
