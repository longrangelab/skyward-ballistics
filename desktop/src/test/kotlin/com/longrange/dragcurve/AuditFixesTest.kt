package com.longrange.dragcurve

import com.longrange.dragcurve.analysis.TnfCompare
import com.longrange.dragcurve.engine.Engine
import com.longrange.dragcurve.engine.TempSpeeds
import com.longrange.dragcurve.engine.Truing
import com.longrange.dragcurve.exchange.ComponentLibrary
import com.longrange.dragcurve.exchange.DragFileFormat
import com.longrange.dragcurve.exchange.FactoryAmmo
import com.longrange.dragcurve.model.Atmosphere
import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.DragModel
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.model.ShotInputs
import com.longrange.dragcurve.model.TempSpeed
import com.longrange.dragcurve.store.JsonProfileStore
import com.longrange.dragcurve.ui.calc.Calibration
import com.longrange.dragcurve.ui.calc.LoadFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AuditFixesTest {
    private val rifle = Rifle(id = "r", name = "Test rifle")
    private val bullet = Bullet(id = "b", name = "175 gr test", diameterIn = 0.308, weightGr = 175.0, lengthIn = 1.24,
        bcPoints = listOf(BcPoint(0.26, 0.0)))

    @Test fun tnfCompareIgnoresTempTableSoDriftAndMatchMvUseRequestedMv() {
        val plain = Load(id = "l1", rifleId = "r", name = "Plain", bulletId = "b", muzzleVelocityFps = 2800.0, powderTempF = 80.0)
        // 59 F falls strictly between the 40 F and 70 F table rows, completely away from powderTempF = 80 F
        val tabled = plain.copy(id = "l2", name = "Tabled",
            tempSpeeds = listOf(TempSpeed(40.0, 2600.0), TempSpeed(70.0, 2700.0)))
        val calc = TnfCompare.Calc()
        assertEquals(calc.driftMil(bullet, plain, 2800.0), calc.driftMil(bullet, tabled, 2800.0), 1e-9)
        assertEquals(calc.driftMil(bullet, plain, 3100.0), calc.driftMil(bullet, tabled, 3100.0), 1e-9)
        val refDrift = calc.driftMil(bullet, plain, 3000.0)
        val mPlain = calc.matchMv(bullet, plain, refDrift) as TnfCompare.MatchMv.At
        val mTabled = calc.matchMv(bullet, tabled, refDrift) as TnfCompare.MatchMv.At
        assertEquals(mPlain.mvFps, mTabled.mvFps, 1.0)
    }

    @Test fun truingSlowLoadDoesNotDropBelowMinMvAndClearsSource() {
        val slowBullet = Bullet(id = "b22", name = "22 sub", diameterIn = 0.223, weightGr = 40.0, dragModel = DragModel.RA4,
            bcPoints = listOf(BcPoint(0.11, 0.0)))
        val slowLoad = Load(id = "l22", rifleId = "r", name = "Slow 22", bulletId = "b22",
            muzzleVelocityFps = 360.0, zeroRangeYd = 25.0, muzzleVelocitySource = FactoryAmmo.MV_BOX)
        val shot = ShotInputs(distanceYd = 50.0, atmosphere = Atmosphere(), spinDrift = false, aeroJump = false)
        // Target hits lower than predicted (requires slower MV, pushing golden-section toward lo bound)
        val predicted = Engine.solve(rifle, slowLoad, slowBullet, shot).at(50.0).comeUpMil
        val res = Truing.muzzleVelocity(rifle, slowLoad, slowBullet, shot, listOf(Truing.Impact(50.0, predicted + 2.0)))
        assertTrue("trued MV must stay above MIN_MV_FPS", res.value >= Engine.MIN_MV_FPS)
        val updated = Calibration.withMv(slowLoad, res.value, shot.ammoTemperatureF)
        assertEquals("", updated.muzzleVelocitySource)
        assertFalse(LoadFlags.MV_PREDICTED in LoadFlags.list(updated))
    }

    @Test fun calibrationMvProblemCatchesOutOfRangeShiftedTempTable() {
        val tabled = Load(id = "lt", rifleId = "r", name = "Tabled", bulletId = "b", muzzleVelocityFps = 1000.0,
            powderTempF = 70.0, tempSpeeds = listOf(TempSpeed(0.0, 320.0)))
        val tooLow = Calibration.withMv(tabled, 950.0, 70.0) // shifts 0 F row to 270 fps (< 300)
        assertNotNull(Calibration.mvProblem(tooLow))
        val ok = Calibration.withMv(tabled, 1020.0, 70.0)
        assertNull(Calibration.mvProblem(ok))
    }

    @Test fun zeroForInterpolatesHeightAndOffsetIndependently() {
        val l = Load(id = "lz", rifleId = "r", name = "Zero shift", bulletId = "b", muzzleVelocityFps = 2800.0,
            powderTempF = 50.0, zeroHeightIn = 0.0, zeroOffsetIn = 0.0,
            tempSpeeds = listOf(
                TempSpeed(0.0, 2700.0, zeroHeightIn = -1.0, zeroOffsetIn = 0.5),
                TempSpeed(25.0, 2750.0, zeroHeightIn = -0.4, zeroOffsetIn = null),
            ))
        val at25 = TempSpeeds.zeroFor(l, 25.0)
        assertEquals(-0.4, at25.zeroHeightIn, 1e-9)
        assertEquals(0.25, at25.zeroOffsetIn, 1e-9)
    }

    @Test fun removeAllRefusesToHalfDeleteWhenFactoryAmmoIsInUse() {
        val store = JsonProfileStore(Files.createTempDirectory("comp-remove").toFile())
        val compBullet = bullet.copy(id = "ep-1", source = "library", collection = ComponentLibrary.COLLECTION)
        val faBullet = bullet.copy(id = "fa-1", name = "CCI SV", source = "library", category = FactoryAmmo.CATEGORY,
            collection = FactoryAmmo.COLLECTION)
        store.updateLibraryCollection(ComponentLibrary.COLLECTION, listOf(compBullet))
        store.updateLibraryCollection(FactoryAmmo.COLLECTION, listOf(faBullet))
        store.saveRifle(rifle)
        store.saveLoad(Load(id = "lfa", rifleId = rifle.id, name = "CCI SV", bulletId = faBullet.id, muzzleVelocityFps = 1070.0))

        // Factory ammo is in use -> removeAll must fail and leave BOTH collections intact
        assertFalse(ComponentLibrary.removeAll(store))
        assertEquals(2, store.libraryBullets().size)

        // Once the ammo no longer uses factory ammo -> removeAll removes both cleanly
        store.deleteLoad("lfa")
        assertTrue(ComponentLibrary.removeAll(store))
        assertTrue(store.libraryBullets().isEmpty())
    }

    @Test fun dragFileFormatSupportsCmfQuotedCommasCommaRowsAndRejectsAmbiguousHeaderless() {
        val cmf = """
            CMF, "Lapua, 139gr Scenar", 0.0090, 0.0067, 0.035, Radar
            0.50, 0.145
            1.00, 0.340
            2.50, 0.230
        """.trimIndent()
        val res = DragFileFormat.importDetailed(cmf)
        val b = res.libs.bullets.single()
        assertEquals("Lapua, 139gr Scenar", b.name)
        assertEquals(3, b.dragCurve.size)
        assertEquals(0.50, b.dragCurve[0].mach, 1e-6)
        assertEquals(0.145, b.dragCurve[0].cd, 1e-6)
        assertEquals(2.50, b.dragCurve[2].mach, 1e-6)
        assertEquals(0.230, b.dragCurve[2].cd, 1e-6)

        // Headerless Cd-first table with Mach <= 1.2 must NOT be silently transposed
        val ambiguous = """
            # name: Subsonic test
            # diameterIn: 0.223
            # weightGr: 40
            0.22 0.30
            0.25 0.70
            0.40 1.05
        """.trimIndent()
        val err = runCatching { DragFileFormat.importDetailed(ambiguous) }.exceptionOrNull()
        assertTrue(err is IllegalArgumentException && err.message!!.contains("header"))

        // Same table with explicit Cd, Mach header succeeds in the right order
        val explicit = """
            # name: Subsonic test
            # diameterIn: 0.223
            # weightGr: 40
            Cd, Mach
            0.22, 0.30
            0.25, 0.70
            0.40, 1.05
        """.trimIndent()
        val ok = DragFileFormat.importDetailed(explicit).libs.bullets.single()
        assertEquals(0.30, ok.dragCurve[0].mach, 1e-6)
        assertEquals(0.22, ok.dragCurve[0].cd, 1e-6)
        assertEquals(1.05, ok.dragCurve[2].mach, 1e-6)
        assertEquals(0.40, ok.dragCurve[2].cd, 1e-6)
    }
}
