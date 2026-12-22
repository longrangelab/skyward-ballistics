package com.longrange.dragcurve

import com.longrange.dragcurve.engine.Engine
import com.longrange.dragcurve.engine.TempSpeeds
import com.longrange.dragcurve.engine.Truing
import com.longrange.dragcurve.model.Atmosphere
import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.model.ShotInputs
import com.longrange.dragcurve.model.TempSpeed
import com.longrange.dragcurve.store.JsonCodec
import com.longrange.dragcurve.ui.calc.CalcGuard
import com.longrange.dragcurve.ui.calc.SpeedBand
import com.longrange.dragcurve.ui.calc.TempDraft
import com.longrange.dragcurve.ui.calc.TempRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ammo temperature table and the transonic/subsonic marks on the range table (1.8). */
class TempTableTest {
    private val rifle = Rifle(id = "r", name = "Test rifle")
    private val bullet = Bullet(id = "b", name = "175 gr test", diameterIn = 0.308, weightGr = 175.0, lengthIn = 1.24,
        bcPoints = listOf(BcPoint(0.26, 0.0)))
    // Main speed 2800 fps at 50 °F; 2700 at 0 °F and 2900 at 100 °F: the example from the request.
    private val load = Load(id = "l", rifleId = "r", name = "Test ammo", bulletId = "b", muzzleVelocityFps = 2800.0,
        powderTempF = 50.0, velocityPerDegFps = 5.0,
        tempSpeeds = listOf(TempSpeed(0.0, 2700.0), TempSpeed(100.0, 2900.0)))

    private fun mv(l: Load, t: Double) = Engine.muzzleVelocity(l, t)

    @Test fun withoutATableTheSpeedChangePerDegreeStillWorks() {
        val plain = load.copy(tempSpeeds = emptyList(), velocityPerDegFps = 1.5)
        assertEquals(2800.0, mv(plain, 50.0), 1e-9)
        assertEquals(2800.0 - 45.0, mv(plain, 20.0), 1e-9)
    }

    @Test fun speedsGoInAStraightLineBetweenTemperatures() {
        assertEquals(2700.0, mv(load, 0.0), 1e-9)
        assertEquals(2750.0, mv(load, 25.0), 1e-9)
        assertEquals(2800.0, mv(load, 50.0), 1e-9)
        assertEquals(2850.0, mv(load, 75.0), 1e-9)
        assertEquals(2900.0, mv(load, 100.0), 1e-9)
    }

    @Test fun aTemperatureAddedInAGapChangesOnlyThatGap() {
        val more = load.copy(tempSpeeds = load.tempSpeeds + TempSpeed(75.0, 2830.0))
        assertEquals(2815.0, mv(more, 62.5), 1e-9)
        assertEquals(2865.0, mv(more, 87.5), 1e-9)
        assertEquals(2750.0, mv(more, 25.0), 1e-9)
    }

    @Test fun pastTheEndsTheTrendCarriesOnAndThePerDegreeNumberIsIgnored() {
        // coldest to hottest: 200 fps over 100 °F = 2 fps per degree (the 5 fps per degree on the ammo isn't used)
        assertEquals(2940.0, mv(load, 120.0), 1e-9)
        assertEquals(2680.0, mv(load, -10.0), 1e-9)
        assertEquals(2.0, TempSpeeds.perDegree(load)!!, 1e-9)
    }

    @Test fun theEngineUsesTheTableSpeed() {
        val cold = ShotInputs(distanceYd = 600.0, atmosphere = Atmosphere(temperatureF = 25.0))
        assertEquals(2750.0, Engine.solve(rifle, load, bullet, cold).muzzleVelocityFps, 1e-6)
    }

    @Test fun zeroShiftsAtATemperatureMoveTheImpactAndAreHeldPastTheEnds() {
        val withZero = load.copy(tempSpeeds = listOf(TempSpeed(0.0, 2700.0, zeroHeightIn = -1.0, zeroOffsetIn = 0.5), TempSpeed(100.0, 2900.0)))
        assertEquals(-0.5, TempSpeeds.zeroFor(withZero, 25.0).zeroHeightIn, 1e-9)
        assertEquals(0.25, TempSpeeds.zeroFor(withZero, 25.0).zeroOffsetIn, 1e-9)
        assertEquals(-1.0, TempSpeeds.zeroFor(withZero, -30.0).zeroHeightIn, 1e-9)
        // the 100 °F row has no zero, so above the main zero (50 °F) the main zero is used
        assertEquals(0.0, TempSpeeds.zeroFor(withZero, 90.0).zeroHeightIn, 1e-9)

        val shot = ShotInputs(distanceYd = 100.0, atmosphere = Atmosphere(temperatureF = 0.0), spinDrift = false, aeroJump = false)
        val a = Engine.solve(rifle, load, bullet, shot).rows.first { it.rangeYd == 100.0 }
        val b = Engine.solve(rifle, withZero, bullet, shot).rows.first { it.rangeYd == 100.0 }
        assertEquals(-1.0, b.pathIn - a.pathIn, 0.02)
        assertEquals(0.5, b.windageIn - a.windageIn, 0.02)
    }

    @Test fun truingMovesTheWholeTable() {
        val t = TempSpeeds.withSpeedAt(load, 25.0, 2770.0)
        assertEquals(2770.0, mv(t, 25.0), 1e-9)
        assertEquals(2720.0, mv(t, 0.0), 1e-9)
        assertEquals(2920.0, mv(t, 100.0), 1e-9)
        assertEquals(2820.0, t.muzzleVelocityFps, 1e-9)

        val shot = ShotInputs(distanceYd = 800.0, atmosphere = Atmosphere(temperatureF = 25.0))
        val target = TempSpeeds.withSpeedAt(load, 25.0, 2700.0)
        val come = Engine.solve(rifle, target, bullet, shot.copy(distanceYd = 800.0)).rows.first { it.rangeYd == 800.0 }.comeUpMil
        val res = Truing.muzzleVelocity(rifle, load, bullet, shot, listOf(Truing.Impact(800.0, come)))
        assertEquals(2700.0, res.value, 2.0)
    }

    @Test fun theTableIsSavedAndReadBack() {
        val l = load.copy(tempSpeeds = listOf(TempSpeed(100.0, 2900.0), TempSpeed(0.0, 2700.0, -0.4, null)))
        val back = JsonCodec.load(JsonCodec.load(l))
        assertEquals(listOf(TempSpeed(0.0, 2700.0, -0.4, null), TempSpeed(100.0, 2900.0)), back.tempSpeeds)
        // older files have no table
        val old = JsonCodec.load(JsonCodec.load(l.copy(tempSpeeds = emptyList())))
        assertTrue(old.tempSpeeds.isEmpty())
    }

    @Test fun badRowsAreCaught() {
        assertNotNull(TempRows.finish(listOf(TempDraft(tempF = 20.0))).second)
        assertEquals(1, TempRows.finish(listOf(TempDraft(), TempDraft(20.0, 2750.0))).first!!.size)
        assertNotNull(TempSpeeds.problem(load.copy(tempSpeeds = listOf(TempSpeed(50.0, 2810.0)))))
        assertNotNull(TempSpeeds.problem(load.copy(tempSpeeds = listOf(TempSpeed(20.0, 100.0)))))
        assertNotNull(TempSpeeds.problem(load.copy(tempSpeeds = listOf(TempSpeed(20.0, 2750.0, zeroHeightIn = 80.0)))))
        assertNull(TempSpeeds.problem(load))
        assertNotNull(CalcGuard.problem(rifle, load.copy(tempSpeeds = listOf(TempSpeed(50.0, 2810.0))), bullet))
    }

    @Test fun anAmmoTemperatureSetsTheSpeedInsteadOfTheAir() {
        val air = ShotInputs(distanceYd = 600.0, atmosphere = Atmosphere(temperatureF = 25.0))
        assertEquals(2750.0, Engine.solve(rifle, load, bullet, air).muzzleVelocityFps, 1e-6)
        val warm = air.copy(ammoTempF = 75.0)
        assertEquals(2850.0, Engine.solve(rifle, load, bullet, warm).muzzleVelocityFps, 1e-6)
        // the air is still 25 °F for the drag, so only the speed changes
        assertEquals(warm.atmosphere, air.atmosphere)
        // per-degree ammo too
        val plain = load.copy(tempSpeeds = emptyList(), velocityPerDegFps = 1.0)
        assertEquals(2825.0, Engine.solve(rifle, plain, bullet, warm).muzzleVelocityFps, 1e-6)
        // saved and read back; blank stays blank
        assertEquals(75.0, JsonCodec.shotInputs(JsonCodec.shotInputs(warm)).ammoTempF!!, 1e-9)
        assertNull(JsonCodec.shotInputs(JsonCodec.shotInputs(air)).ammoTempF)
        // truing at an ammo temperature sets the speed at that temperature
        val target = TempSpeeds.withSpeedAt(load, 75.0, 2800.0)
        val come = Engine.solve(rifle, target, bullet, warm.copy(distanceYd = 800.0)).rows.first { it.rangeYd == 800.0 }.comeUpMil
        val res = Truing.muzzleVelocity(rifle, load, bullet, warm.copy(distanceYd = 800.0), listOf(Truing.Impact(800.0, come)))
        assertEquals(2800.0, res.value, 2.0)
    }

    @Test fun rangeTableRowsAreMarkedTransonicAndSubsonic() {
        assertEquals(SpeedBand.SUPERSONIC, SpeedBand.of(1.2))
        assertEquals(SpeedBand.TRANSONIC, SpeedBand.of(1.19))
        assertEquals(SpeedBand.TRANSONIC, SpeedBand.of(1.0))
        assertEquals(SpeedBand.SUBSONIC, SpeedBand.of(0.99))
        val sol = Engine.solve(rifle, load, bullet, ShotInputs(distanceYd = 1500.0), maxRangeYd = 1500.0, stepYd = 100.0)
        val bands = sol.rows.map { SpeedBand.of(it.mach) }
        assertEquals(SpeedBand.SUPERSONIC, bands.first())
        assertTrue(SpeedBand.TRANSONIC in bands)
        assertEquals("bands only go down with distance", bands, bands.sortedBy { it.ordinal })
    }
}
