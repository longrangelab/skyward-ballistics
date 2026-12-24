package com.longrange.dragcurve.exchange

import com.longrange.dragcurve.model.Libraries
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.ui.calc.LoadFlags
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Muzzle velocity from an Empirical Precision backup: its velocitySource and the rifle it was set for (truedFirearmId). */
class EmpiricalSpeedTest {
    private val fps = 2710.0
    private val mps = fps / Ep.FPS_PER_MPS

    private fun firearm(id: String, name: String) = JSONObject()
        .put("id", id).put("nickname", name).put("cartridgeId", "CTG_65CM").put("twistDirection", "right")
        .put("twistRateMm", 203.2).put("sightOverBoreMm", 38.1)

    private fun backup(load: JSONObject, sessions: List<JSONObject> = emptyList(), rifleData: List<JSONObject> = emptyList()): String = JSONObject()
        .put("format", Ep.BACKUP_FORMAT).put("version", Ep.BACKUP_VERSION).put("exportedAt", "2026-12-22T00:00:00Z")
        .put("tombstones", JSONArray())
        .put("tables", JSONObject()
            .put("firearms", JSONArray().put(firearm("f_a", "Bergara")).put(firearm("f_b", "Tikka")))
            .put("loads", JSONArray().put(load))
            .put("sessions", JSONArray(sessions))
            .put("firearmLoads", JSONArray(rifleData))
            .put("bullets", JSONArray().put(JSONObject()
                .put("id", "b_test").put("name", "Test 140").put("diameterId", "DIA_264_H8J4")
                .put("physis", JSONObject().put("weightGrams", 140 * Ep.GRAMS_PER_GRAIN))
                .put("ballistics", JSONObject().put("g7BC", 0.315).put("g1BC", 0.62)))))
        .toString()

    private fun load(vararg kv: Pair<String, Any>) = JSONObject().put("id", "l_1").put("cartridgeId", "CTG_65CM")
        .put("bulletId", "b_test").also { o -> kv.forEach { (k, v) -> o.put(k, v) } }

    private fun import(text: String, current: Libraries = Libraries()) =
        EmpiricalLink.refresh(text, current, resolveBullet = { null })

    private fun Libraries.rifleOf(l: Load) = rifles.first { it.id == l.rifleId }

    @Test fun truedSpeedGoesOnItsRifleWithItsSource() {
        val (libs, _) = import(backup(load("velocityMps" to mps, "velocitySource" to "trued", "truedFirearmId" to "f_b")))
        val ld = libs.loads.single()
        assertEquals(fps, ld.muzzleVelocityFps, 0.05)
        assertEquals("Tikka", libs.rifleOf(ld).name)
        assertEquals(EmpiricalLink.MV_TRUED + " for 'Tikka'", ld.muzzleVelocitySource)
        assertFalse(LoadFlags.MV_PREDICTED in LoadFlags.list(ld))
    }

    @Test fun rifleOfTheSpeedBeatsTheSessionRifle() {
        val s = JSONObject().put("id", "s1").put("loadId", "l_1").put("firearmId", "f_a")
        val (libs, _) = import(backup(load("velocityMps" to mps, "velocitySource" to "measured", "truedFirearmId" to "f_b"), listOf(s)))
        val ld = libs.loads.single()
        assertEquals("Tikka", libs.rifleOf(ld).name)
        assertEquals(EmpiricalLink.MV_MEASURED + " for 'Tikka'", ld.muzzleVelocitySource)
    }

    @Test fun missingSourceIsReadAsEpReadsIt() {
        val trued = import(backup(load("velocityMps" to mps, "truedFirearmId" to "f_a"))).first.loads.single()
        assertTrue(trued.muzzleVelocitySource.startsWith(EmpiricalLink.MV_TRUED))
        val predicted = import(backup(load("velocityMps" to mps))).first.loads.single()
        assertEquals(EmpiricalLink.MV_PREDICTED, predicted.muzzleVelocitySource)
        assertTrue(LoadFlags.MV_PREDICTED in LoadFlags.list(predicted))
    }

    @Test fun manualSpeedWithoutRifle() {
        val ld = import(backup(load("velocityMps" to mps, "velocitySource" to "manual"))).first.loads.single()
        assertEquals(EmpiricalLink.MV_MANUAL, ld.muzzleVelocitySource)
        assertEquals(fps, ld.muzzleVelocityFps, 0.05)
    }

    @Test fun refreshUpdatesTheSpeedOnItsRifle() {
        val first = import(backup(load("velocityMps" to mps, "velocitySource" to "trued", "truedFirearmId" to "f_b"))).first
        val faster = (fps + 25) / Ep.FPS_PER_MPS
        val ld = import(backup(load("velocityMps" to faster, "velocitySource" to "trued", "truedFirearmId" to "f_b")), first).first.loads.single()
        assertEquals(fps + 25, ld.muzzleVelocityFps, 0.05)
    }

    @Test fun ammoOnAnotherEpRifleKeepsItsOwnSpeed() {
        val first = import(backup(load("velocityMps" to mps, "velocitySource" to "trued", "truedFirearmId" to "f_b"))).first
        val bergara = first.rifles.first { it.name == "Bergara" }
        val moved = first.copy(loads = first.loads.map { it.copy(rifleId = bergara.id, muzzleVelocityFps = 2650.0, muzzleVelocitySource = "") })
        val faster = (fps + 25) / Ep.FPS_PER_MPS
        val (libs, report) = import(backup(load("velocityMps" to faster, "velocitySource" to "trued", "truedFirearmId" to "f_b")), moved)
        val ld = libs.loads.single()
        assertEquals(bergara.id, ld.rifleId)
        assertEquals(2650.0, ld.muzzleVelocityFps, 0.0)
        assertTrue(report.messages.any { "is for 'Tikka'" in it })
    }

    @Test fun importIntoAnotherRifleFlagsTheSpeed() {
        val first = import(backup(load())).first
        val bergara = first.rifles.first { it.name == "Bergara" }
        val text = backup(load("velocityMps" to mps, "velocitySource" to "trued", "truedFirearmId" to "f_b"))
        val (libs, _) = EmpiricalLink.importSelected(text, first.copy(loads = emptyList()), { null }, emptyList(),
            EmpiricalLink.Choice(loadIds = setOf("l_1"), targetRifleId = bergara.id))
        val ld = libs.loads.single()
        assertEquals(bergara.id, ld.rifleId)
        assertEquals(fps, ld.muzzleVelocityFps, 0.05)
        assertTrue(AmmoCopy.mvFromOther(ld))
        assertTrue(LoadFlags.MV_OTHER_FIREARM in LoadFlags.list(ld))
    }

    @Test fun previewShowsTheSourceAndRifle() {
        val text = backup(load("velocityMps" to mps, "velocitySource" to "trued", "truedFirearmId" to "f_b"))
        val item = EmpiricalLink.preview(text, Libraries(), { null }, emptyList()).loads.single()
        assertEquals(fps, item.mvFps!!, 0.05)
        assertEquals("f_b", item.epFirearmId)
        assertEquals("Tikka", item.firearmName)
        val first = import(text).first
        assertEquals(EmpiricalLink.Status.SAME, EmpiricalLink.preview(text, first, { null }, emptyList()).loads.single().status)
    }

    private fun rifleData(firearm: String, vararg kv: Pair<String, Any>) = JSONObject()
        .put("id", "fl:$firearm:l_1").put("firearmId", firearm).put("loadId", "l_1").also { o -> kv.forEach { (k, v) -> o.put(k, v) } }

    private fun zero(xIn: Double, yIn: Double) = arrayOf<Pair<String, Any>>("zeroOffsetXMm" to xIn * Ep.MM, "zeroOffsetYMm" to yIn * Ep.MM)

    @Test fun rifleDataGivesSpeedAndZeroOnItsRifle() {
        val row = rifleData("f_b", "velocityMps" to mps, "velocitySource" to "measured", "zeroDistance" to 100, "zeroDistanceUnits" to "yards", *zero(0.2, -0.5))
        val (libs, report) = import(backup(load(), rifleData = listOf(row)))
        val ld = libs.loads.single()
        assertEquals("Tikka", libs.rifleOf(ld).name)
        assertEquals(fps, ld.muzzleVelocityFps, 0.05)
        assertEquals(EmpiricalLink.MV_MEASURED + " for 'Tikka'", ld.muzzleVelocitySource)
        assertEquals(100.0, ld.zeroRangeYd, 0.0)
        assertEquals(-0.5, ld.zeroHeightIn, 1e-9)
        assertEquals(0.2, ld.zeroOffsetIn, 1e-9)
        assertTrue(report.messages.any { "100 yd, 0.5 in low, 0.2 in right" in it })
    }

    @Test fun rifleDataBeatsTheSpeedOnTheLoad() {
        val row = rifleData("f_a", "velocityMps" to (fps + 40) / Ep.FPS_PER_MPS, "velocitySource" to "trued")
        val ld = import(backup(load("velocityMps" to mps, "velocitySource" to "manual"), rifleData = listOf(row))).first.loads.single()
        assertEquals(fps + 40, ld.muzzleVelocityFps, 0.05)
        assertEquals(EmpiricalLink.MV_TRUED + " for 'Bergara'", ld.muzzleVelocitySource)
    }

    @Test fun zeroInMetresAndBlankDistance() {
        val metres = import(backup(load(), rifleData = listOf(rifleData("f_a", "zeroDistance" to 100, "zeroDistanceUnits" to "meters")))).first.loads.single()
        assertEquals(109.36, metres.zeroRangeYd, 0.0)
        val blank = import(backup(load(), rifleData = listOf(rifleData("f_a", *zero(0.0, 1.0))))).first.loads.single()
        assertEquals(100.0, blank.zeroRangeYd, 0.0)
        assertEquals(1.0, blank.zeroHeightIn, 1e-9)
    }

    @Test fun rifleDataOnTwoRiflesMakesAmmoOnEach() {
        val a = rifleData("f_a", "velocityMps" to mps, "velocitySource" to "measured", *zero(0.1, 0.3))
        val b = rifleData("f_b", "velocityMps" to (fps - 30) / Ep.FPS_PER_MPS, "velocitySource" to "measured", *zero(-0.4, 0.0))
        val libs = import(backup(load(), rifleData = listOf(a, b))).first
        assertEquals(2, libs.loads.size)
        val onA = libs.loads.single { libs.rifleOf(it).name == "Bergara" }
        val onB = libs.loads.single { libs.rifleOf(it).name == "Tikka" }
        assertEquals(fps, onA.muzzleVelocityFps, 0.05); assertEquals(0.3, onA.zeroHeightIn, 1e-9)
        assertEquals(fps - 30, onB.muzzleVelocityFps, 0.05); assertEquals(-0.4, onB.zeroOffsetIn, 1e-9)
        assertEquals(onA.externalRef, onB.externalRef)
        // A second import changes nothing and makes no third ammo.
        val again = import(backup(load(), rifleData = listOf(a, b)), libs)
        assertEquals(libs.loads, again.first.loads)
    }

    @Test fun zeroSetInSkywardIsKeptUntilItChangesInEmpirical() {
        val text = backup(load(), rifleData = listOf(rifleData("f_a", *zero(0.2, 0.5))))
        val first = import(text).first
        val edited = first.copy(loads = first.loads.map { it.copy(zeroHeightIn = 0.75) })
        assertEquals(0.75, import(text, edited).first.loads.single().zeroHeightIn, 1e-9)
        assertEquals(EmpiricalLink.Status.SAME, EmpiricalLink.preview(text, edited, { null }, emptyList()).loads.single().status)
        val moved = backup(load(), rifleData = listOf(rifleData("f_a", *zero(0.2, 0.9))))
        assertEquals(0.9, import(moved, edited).first.loads.single().zeroHeightIn, 1e-9)
    }

    @Test fun existingAmmoTakesTheNewRifleData() {
        val first = import(backup(load("velocityMps" to mps, "velocitySource" to "manual"))).first
        val row = rifleData("f_a", "velocityMps" to (fps + 10) / Ep.FPS_PER_MPS, "velocitySource" to "measured", *zero(0.0, -0.25))
        val ld = import(backup(load("velocityMps" to mps, "velocitySource" to "manual"), rifleData = listOf(row)), first).first.loads.single()
        assertEquals(fps + 10, ld.muzzleVelocityFps, 0.05)
        assertEquals(-0.25, ld.zeroHeightIn, 1e-9)
    }

    @Test fun previewShowsTheRifleDataZero() {
        val text = backup(load(), rifleData = listOf(rifleData("f_a", "velocityMps" to mps, "velocitySource" to "measured", *zero(0.2, -0.5)),
            rifleData("f_b", "velocityMps" to mps)))
        val item = EmpiricalLink.preview(text, Libraries(), { null }, emptyList()).loads.single()
        assertEquals(EmpiricalLink.MV_MEASURED + " for 'Bergara'", item.mvSource)
        assertTrue(item.zero, item.zero.startsWith("100 yd, 0.5 in low, 0.2 in right"))
        assertEquals(listOf("Tikka"), item.alsoOn)
        assertEquals(EmpiricalLink.Status.SAME, EmpiricalLink.preview(text, import(text).first, { null }, emptyList()).loads.single().status)
    }

    @Test fun zeroNoteSaysWhereTheZeroCameFrom() {
        val libs = import(backup(load(), rifleData = listOf(rifleData("f_a", *zero(0.2, 0.5))))).first
        assertTrue(LoadFlags.zeroNote(libs.loads.single())!!.contains("rifle data"))
        val none = import(backup(load())).first.loads.single()
        assertTrue(LoadFlags.zeroNote(none)!!.contains("no zero"))
        assertEquals(null, LoadFlags.zeroNote(none.copy(zeroConfirmed = true)))
    }
}
