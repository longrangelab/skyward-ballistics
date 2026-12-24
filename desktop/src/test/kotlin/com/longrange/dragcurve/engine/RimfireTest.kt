package com.longrange.dragcurve.engine

import com.longrange.dragcurve.exchange.Ep
import com.longrange.dragcurve.exchange.FactoryAmmo
import com.longrange.dragcurve.exchange.LibraryFiles
import com.longrange.dragcurve.exchange.SkywardFormat
import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.CdPoint
import com.longrange.dragcurve.model.DragModel
import com.longrange.dragcurve.model.Libraries
import com.longrange.dragcurve.model.LibraryKind
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.model.ShotInputs
import com.longrange.dragcurve.store.JsonCodec
import com.longrange.dragcurve.ui.calc.BcSelection
import com.longrange.dragcurve.ui.calc.BulletSearch
import com.longrange.dragcurve.ui.calc.DragSource
import com.longrange.dragcurve.ui.calc.LoadFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RimfireTest {
    /** The curve the old Skyward library had for Lapua Polar Biathlon: fitted past its data at both ends. */
    private val brokenCurve = listOf(
        0.125 to 0.12948, 0.175 to 0.12016, 0.225 to 0.11076, 0.275 to 0.1009, 0.325 to 0.08976, 0.375 to 1.5324,
        0.425 to 0.4766, 0.475 to 0.28236, 0.525 to 0.23495, 0.575 to 0.21953, 0.625 to 0.21474, 0.675 to 0.21406,
        0.725 to 0.21644, 0.775 to 0.22088, 0.825 to 0.21943, 0.85 to 0.21689, 0.875 to 0.22876, 0.9 to 0.26057,
        0.925 to 0.31805, 0.95 to 0.38581, 0.975 to 0.50171, 1.0 to 0.42051, 1.025 to 0.50513, 1.05 to 0.67495,
        1.075 to 0.87627, 1.1 to 1.07857, 1.125 to 1.37825, 1.15 to 4.46541, 1.175 to 7.40571, 1.2 to 10.48862,
    ).map { CdPoint(it.first, it.second) }
    private val brokenRows = listOf(BcPoint(0.021, 1100.0), BcPoint(0.065, 900.0), BcPoint(0.064, 700.0), BcPoint(0.058, 500.0), BcPoint(0.059, 0.0))
    private val oldPolar = Bullet(id = "lib-22-lr-40-gr-lapua-polar-biathlon", maker = "Rimfire", name = "22 LR 40 GR LAPUA POLAR BIATHLON",
        diameterIn = 0.223, weightGr = 40.0, dragModel = DragModel.G7, bcPoints = brokenRows, dragCurve = brokenCurve, source = "library")
    private val ra4Polar = Bullet(id = "fa-polar", maker = "Lapua", name = ".22 LR Polar Biathlon", diameterIn = 0.223, weightGr = 40.0,
        dragModel = DragModel.RA4, bcPoints = listOf(BcPoint(0.1344, 0.0)), caliber = ".22 LR", category = FactoryAmmo.CATEGORY,
        collection = FactoryAmmo.COLLECTION, source = "library", externalIds = mapOf(FactoryAmmo.BOX_FPS to "1105.6"))
    private val rifle = Rifle(id = "r", name = "22", twistIn = 16.0)

    @Test fun brokenRimfireCurveAndRowsAreCaught() {
        assertNotNull(DragCheck.curve(brokenCurve))
        assertNotNull(DragCheck.bcRows(DragModel.G7, brokenRows, 40.0, 0.223))
        assertFalse(DragCheck.bullet(oldPolar).ok)
    }

    @Test fun realDragPasses() {
        // the curve an RA4 BC stands for, a G7 curve, and ordinary banded G7 rows
        assertNull(DragCheck.curve(DragTables.curveFor(DragModel.RA4, 0.1344, 40.0, 0.223)))
        assertNull(DragCheck.curve(DragTables.curveFor(DragModel.G7, 0.30, 140.0, 0.264)))
        assertNull(DragCheck.curve(DragTables.curveFor(DragModel.G1, 0.30, 168.0, 0.308)))
        assertNull(DragCheck.bcRows(DragModel.G7, listOf(BcPoint(0.33, 2400.0), BcPoint(0.341, 1800.0), BcPoint(0.234, 0.0)), 210.0, 0.308))
        assertNull(DragCheck.bcRows(DragModel.RA4, ra4Polar.bcPoints, 40.0, 0.223))
        // wadcutters are terrible, but real
        assertNull(DragCheck.bcRows(DragModel.G7, listOf(BcPoint(0.0141, 0.0)), 83.0, 0.311))
    }

    @Test fun importLeavesOutBulletsWithNothingRealToFly() {
        val text = SkywardFormat.export(LibraryKind.BULLETS, Libraries(bullets = listOf(oldPolar, ra4Polar))) { null }
        val res = LibraryFiles.parse(SkywardFormat, text)
        assertEquals(listOf("fa-polar"), res.libs.bullets.map { it.id })
        assertTrue(res.messages.any { it.contains("POLAR BIATHLON") && it.contains("left out") })
    }

    @Test fun aBadCurveGoesButGoodRowsStay() {
        val b = oldPolar.copy(bcPoints = listOf(BcPoint(0.065, 0.0)))
        val (out, msgs) = DragCheck.clean(listOf(b))
        assertTrue(out.single().dragCurve.isEmpty())
        assertEquals(listOf(BcPoint(0.065, 0.0)), out.single().bcPoints)
        assertTrue(msgs.single().contains("drag curve"))
    }

    @Test fun ammoKeepsItsBulletEvenWhenTheDataIsBad() {
        val (out, _) = DragCheck.clean(listOf(oldPolar), keep = setOf(oldPolar.id))
        assertEquals(oldPolar.id, out.single().id)
        assertTrue(out.single().bcPoints.isEmpty() && out.single().dragCurve.isEmpty())
    }

    @Test fun aBrokenCurveIsNotOfferedAsTheBestAndIsFlagged() {
        assertEquals(DragSource.BULLET, BcSelection.default(oldPolar))
        assertTrue(BcSelection.curveNote(oldPolar).startsWith("⚠"))
        val load = Load(id = "l", rifleId = "r", name = "", bulletId = oldPolar.id, muzzleVelocityFps = 1080.0, dragModelOverride = DragModel.CUSTOM)
        assertTrue(LoadFlags.BAD_DRAG in LoadFlags.list(load, oldPolar))
        val good = load.copy(bulletId = ra4Polar.id, dragModelOverride = null)
        assertFalse(LoadFlags.BAD_DRAG in LoadFlags.list(good, ra4Polar))
    }

    @Test fun ra4FliesLikeTheCurveItStandsFor() {
        val load = Load(id = "l", rifleId = "r", name = "", bulletId = ra4Polar.id, muzzleVelocityFps = 1080.0, zeroRangeYd = 50.0)
        val asCurve = ra4Polar.copy(dragModel = DragModel.CUSTOM, bcPoints = emptyList(),
            dragCurve = DragTables.curveFor(DragModel.RA4, 0.1344, 40.0, 0.223))
        val shot = ShotInputs(distanceYd = 200.0)
        val a = Engine.solve(rifle, load, ra4Polar, shot).rows.last()
        val b = Engine.solve(rifle, load, asCurve, shot).rows.last()
        assertEquals(a.comeUpMil, b.comeUpMil, 0.01)
        // and not like a G7 BC of the same number, which would be wildly off
        val g7 = Engine.solve(rifle, load, ra4Polar.copy(dragModel = DragModel.G7), shot).rows.last()
        assertTrue(kotlin.math.abs(g7.comeUpMil - a.comeUpMil) > 0.5)
    }

    @Test fun ra4SavesSoOlderVersionsFlyItRight() {
        val o = JsonCodec.bullet(ra4Polar)
        assertEquals("CUSTOM", o.getString("dragModel"))
        assertEquals("RA4", o.getString("bcModel"))
        assertTrue(o.getJSONArray("dragCurve").length() > 10)
        val back = JsonCodec.bullet(o)
        assertEquals(DragModel.RA4, back.dragModel)
        assertTrue(back.dragCurve.isEmpty())
        assertEquals(ra4Polar.bcPoints, back.bcPoints)
        // a version that ignores bcModel flies the curve, which matches the RA4 BC
        val old = JsonCodec.bullet(JsonCodec.bullet(ra4Polar).apply { remove("bcModel") })
        assertEquals(DragModel.CUSTOM, old.dragModel)
        val load = Load(id = "l", rifleId = "r", name = "", bulletId = ra4Polar.id, muzzleVelocityFps = 1080.0, zeroRangeYd = 50.0)
        val shot = ShotInputs(distanceYd = 200.0)
        assertEquals(Engine.solve(rifle, load, ra4Polar, shot).rows.last().comeUpMil, Engine.solve(rifle, load, old, shot).rows.last().comeUpMil, 0.01)
    }

    @Test fun empiricalLevelComesFromTheCurvesOwnSpan() {
        // a subsonic curve ending at Mach 1.2: before, its last Cd was held out to Mach 2.7 and set the BC
        val sd = DragTables.sd(40.0, 0.223)
        val curve = DragTables.curveFor(DragModel.G7, 0.07, 40.0, 0.223).filter { it.mach <= 1.2 }
        val d = Ep.toEpDrag(curve, sd)
        assertEquals(0.07, d.g7BC, 0.001)
        d.f7.forEach { assertEquals(1.0, it, 0.01) }
        // a full curve still anchors on Mach 1.35-2.7
        val full = Ep.toEpDrag(DragTables.curveFor(DragModel.G7, 0.30, 140.0, 0.264), DragTables.sd(140.0, 0.264))
        assertEquals(0.30, full.g7BC, 0.001)
    }

    private val page = """{"total":4,"limit":500,"offset":0,"items":[
        {"id":"RFA_LAPUA_22LR_5971163F63FC","name":".22 LR Polar Biathlon","manufacturer_name":"Lapua","cartridge_name":".22 LR",
         "bullet_weight_gr":40,"muzzle_velocity_fps":1105.6,"bc_ra4":0.1344,"bc_ra4_basis":"fitted_from_table","bc_g1":0.172,
         "bc_g1_basis":"published","bullet_length_in":null,"bullet_diameter_in":null,"nominal_bullet_diameter_in":0.223,"typical_twist_in":16},
        {"id":"RFA_X_22LR_A","name":"Odd diameter","manufacturer_name":"CCI","cartridge_name":".22 LR","bullet_weight_gr":40,
         "muzzle_velocity_fps":1070,"bc_ra4":0.11,"bc_g1":null,"bullet_diameter_in":0.2,"nominal_bullet_diameter_in":0.223},
        {"id":"RFA_X_22WMR_B","name":"Maxi-Mag","manufacturer_name":"CCI","cartridge_name":".22 WMR","bullet_weight_gr":40,
         "muzzle_velocity_fps":1875,"bc_ra4":null,"bc_g1":0.11,"nominal_bullet_diameter_in":0.224},
        {"id":"RFA_X_NOBC","name":"No BC","manufacturer_name":"SK","cartridge_name":".22 LR","bullet_weight_gr":40,"bc_ra4":null,"bc_g1":null,
         "nominal_bullet_diameter_in":0.223}]}"""

    @Test fun factoryAmmoComesInAsRa4Bullets() {
        val p = FactoryAmmo.download { page }
        assertEquals(3, p.bullets.size)
        val polar = p.bullets.first { it.name == ".22 LR Polar Biathlon" }
        assertEquals(DragModel.RA4, polar.dragModel)
        assertEquals(0.1344, polar.bcPoints.single().bc, 1e-9)
        assertEquals(1105.6, FactoryAmmo.boxFps(polar)!!, 1e-9)
        assertEquals(FactoryAmmo.COLLECTION, polar.collection)
        assertEquals(0.223, p.bullets.first { it.name == "Odd diameter" }.diameterIn, 1e-9)
        assertEquals(DragModel.G1, p.bullets.first { it.name == "Maxi-Mag" }.dragModel)
        assertTrue(p.messages.any { it.contains("No BC") })
    }

    @Test fun factoryAmmoIsFoundByCartridgeAnyWayItIsWritten() {
        val polar = FactoryAmmo.download { page }.bullets.first { it.name == ".22 LR Polar Biathlon" }
        listOf("22lr", "22 lr", ".22 LR", "22LR", "22 long rifle", "lapua", "polar biathlon", "factory ammo").forEach {
            assertTrue("'$it' should find it", BulletSearch.matches(polar, it))
        }
        assertFalse(BulletSearch.matches(polar, "22wmr"))
    }

    @Test fun newAmmoStartsFromTheBoxSpeed() {
        val fresh = Load(id = "l", rifleId = "r", name = "", bulletId = "", muzzleVelocityFps = 2800.0)
        val l = FactoryAmmo.withBoxSpeed(fresh, ra4Polar, newAmmo = true)
        assertEquals(1105.6, l.muzzleVelocityFps, 1e-9)
        assertTrue(LoadFlags.MV_PREDICTED in LoadFlags.list(l))
        // a measured speed on saved ammo stays
        val measured = fresh.copy(muzzleVelocityFps = 1062.0)
        assertEquals(1062.0, FactoryAmmo.withBoxSpeed(measured, ra4Polar, newAmmo = false).muzzleVelocityFps, 1e-9)
    }
}
