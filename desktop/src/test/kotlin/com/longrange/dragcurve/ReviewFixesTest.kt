package com.longrange.dragcurve

import com.longrange.dragcurve.desktop.CalcCore
import com.longrange.dragcurve.engine.Engine
import com.longrange.dragcurve.exchange.BulletCsvFormat
import com.longrange.dragcurve.exchange.Ep
import com.longrange.dragcurve.fill.AppAmmo
import com.longrange.dragcurve.fill.AppFirearm
import com.longrange.dragcurve.fill.AppImport
import com.longrange.dragcurve.fill.CaptureConvert
import com.longrange.dragcurve.fill.CapturedProfile
import com.longrange.dragcurve.fill.ImportMerge
import com.longrange.dragcurve.model.AngleUnit
import com.longrange.dragcurve.model.AppSettings
import com.longrange.dragcurve.model.Atmosphere
import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.DragModel
import com.longrange.dragcurve.model.Libraries
import com.longrange.dragcurve.model.LibraryKind
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.model.ShotInputs
import com.longrange.dragcurve.model.SpinDriftModel
import com.longrange.dragcurve.model.TwistDirection
import com.longrange.dragcurve.store.JsonCodec
import com.longrange.dragcurve.store.JsonProfileStore
import com.longrange.dragcurve.sync.RemoteFile
import com.longrange.dragcurve.sync.RemoteMeta
import com.longrange.dragcurve.sync.SyncEngine
import com.longrange.dragcurve.ui.calc.BcSelection
import com.longrange.dragcurve.ui.calc.BulletBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import kotlin.math.abs

/** Regression tests for the fixes in 1.7.3 (independent code review, SB-xx numbers). */
class ReviewFixesTest {
    private val rifle = Rifle(id = "r", name = "Test rifle")
    private val bullet = Bullet(id = "b", name = "175 gr test", diameterIn = 0.308, weightGr = 175.0, lengthIn = 1.24,
        bcPoints = listOf(BcPoint(0.26, 0.0)))
    private val load = Load(id = "l", rifleId = "r", name = "Test ammo", bulletId = "b", muzzleVelocityFps = 2600.0)

    // SB-01
    @Test fun spinDriftIsZeroAtTheZeroRangeInBothModels() {
        for (model in SpinDriftModel.values()) for (zr in listOf(100.0, 300.0, 600.0, 1000.0)) {
            val l = load.copy(zeroRangeYd = zr)
            val shot = ShotInputs(distanceYd = zr, spinDrift = true, spinDriftModel = model, aeroJump = false)
            val row = Engine.solve(rifle, l, bullet, shot).rows.first { it.rangeYd == zr }
            assertEquals("$model at $zr yd", 0.0, row.spinDriftIn, 1e-6)
            assertEquals("$model at $zr yd", 0.0, row.windageMil, 1e-6)
        }
        // and drift still grows past the zero
        val far = Engine.solve(rifle, load, bullet, ShotInputs(distanceYd = 1000.0, spinDrift = true)).rows.last()
        assertTrue(far.spinDriftIn > 1.0)
    }

    // SB-02
    @Test fun machIsMeasuredThroughTheAir() {
        fun at1000(windMph: Double, angle: Double) =
            Engine.solve(rifle, load, bullet, ShotInputs(distanceYd = 1000.0, windSpeed1Mph = windMph, windAngleDeg = angle,
                spinDrift = false, aeroJump = false)).rows.last()
        val calm = at1000(0.0, 90.0)
        val soundFps = calm.velocityFps / calm.mach
        val head = at1000(30.0, 0.0)
        val tail = at1000(30.0, 180.0)
        val windFps = 30.0 * 5280.0 / 3600.0
        assertEquals(head.velocityFps + windFps, head.mach * soundFps, 1.0)
        assertEquals(tail.velocityFps - windFps, tail.mach * soundFps, 1.0)
        assertTrue("a headwind must not make the bullet look subsonic", head.mach > 1.0)
    }

    // SB-03
    @Test fun machCrossingsDontDependOnTheTableStep() {
        val shot = ShotInputs(distanceYd = 1000.0, spinDrift = false, aeroJump = false)
        val table = Engine.solve(rifle, load, bullet, shot, maxRangeYd = 1000.0, stepYd = 50.0)
        val single = Engine.solve(rifle, load, bullet, shot, maxRangeYd = 1000.0, stepYd = 1000.0)
        assertNotNull(table.transonicYd)
        assertEquals(table.transonicYd!!, single.transonicYd!!, 1.0)
    }

    // SB-05
    @Test fun aMuzzleVelocityBelow300FpsIsRefused() {
        val steep = load.copy(velocityPerDegFps = 30.0, powderTempF = 59.0)
        val cold = ShotInputs(atmosphere = Atmosphere(temperatureF = -60.0))
        val e = runCatching { Engine.solve(rifle, steep, bullet, cold) }.exceptionOrNull()
        assertTrue(e is IllegalArgumentException && e.message!!.contains("speed change per degree"))
    }

    // SB-09
    @Test fun desktopTableKeepsTheTargetAndZeroRows() {
        val s = AppSettings()
        val shot = ShotInputs(distanceYd = 425.0)
        val l = load.copy(zeroRangeYd = 115.0)
        val c = CalcCore.solve(rifle, l, bullet, shot, s)
        val ranges = CalcCore.tableRows(c.solution, s, listOf(425.0, 115.0)).map { it.rangeYd }
        assertTrue(425.0 in ranges && 115.0 in ranges)
    }

    // SB-14
    @Test fun copyToMyBulletsDropsLibraryMarkers() {
        val old = bullet.copy(id = "lib~1", source = "library", replacedBy = "lib", externalIds = mapOf(Ep.KEY to "ep-1", "other" to "x"))
        val copy = BulletBook.copyOf(old, "mine", emptyList())
        assertEquals("", copy.replacedBy)
        assertNull(copy.externalIds[Ep.KEY])
        assertEquals("x", copy.externalIds["other"])
    }

    // SB-15
    @Test fun bcLimitsMatchTheBulletEditor() {
        assertNotNull(BcSelection.validate(listOf(BcPoint(1.8, 0.0))))
        assertNotNull(BcSelection.validate(listOf(BcPoint(0.02, 0.0))))
        assertNull(BcSelection.validate(listOf(BcPoint(0.3, 0.0))))
    }

    // SB-13
    @Test fun bulletCsvKeepsSeasonalBcs() {
        val seasonal = bullet.copy(seasonalBcPoints = mapOf("cold" to listOf(BcPoint(0.25, 0.0)),
            "hot" to listOf(BcPoint(0.27, 0.0), BcPoint(0.26, 2000.0))))
        val csv = BulletCsvFormat.export(LibraryKind.BULLETS, Libraries(bullets = listOf(seasonal))) { null }
        val back = BulletCsvFormat.import(csv).bullets.single()
        assertEquals(seasonal.seasonalBcPoints, back.seasonalBcPoints)
    }

    // SB-20: enum case
    @Test fun dragModelOverrideReadsAnyCase() {
        val o = JsonCodec.load(load.copy(dragModelOverride = DragModel.G1)).put("dragModelOverride", "g7")
        assertEquals(DragModel.G7, JsonCodec.load(o).dragModelOverride)
    }

    // SB-07
    @Test fun reimportKeepsTheBcChoiceAndTruingMadeInSkyward() {
        val f = AppFirearm(name = "6.5 CM", twistIn = 8.0, twistDirection = TwistDirection.RIGHT, sightHeightIn = 1.8, sightOffsetIn = 0.0,
            elevationUnit = AngleUnit.MIL, elevationClick = 0.1, windageUnit = AngleUnit.MIL, windageClick = 0.1,
            elevationCorrection = 1.0, windageCorrection = 1.0)
        val a = AppAmmo(firearm = "6.5 CM", name = "140 ELD", diameterIn = 0.264, weightGr = 140.0, lengthIn = 1.4, noseLengthIn = null,
            muzzleVelocityFps = 2700.0, atmosphereStandard = "ICAO", dragModel = DragModel.G7, dragModelText = "G7", dragScaleFactor = 1.0,
            bcPoints = listOf(BcPoint(0.315, 0.0)), powderTempF = null, velocityPerDegFps = 0.0, zeroRangeYd = 100.0,
            zeroHeightIn = 0.0, zeroOffsetIn = 0.0, zeroAtmosphere = null, notes = "")
        val data = AppImport(firearms = listOf(f), ammo = listOf(a))
        var n = 0
        val ids = { k: String -> "$k-${n++}" }
        val first = ImportMerge.build(data, setOf(f.name), setOf(ImportMerge.ammoKey(a)), Libraries(), 1000L, ids)
        val trued = first.libs.loads.single().copy(dragModelOverride = DragModel.G1, bcPointsOverride = listOf(BcPoint(0.6, 0.0)),
            dragScaleFactor = 1.04)
        val existing = Libraries(rifles = first.libs.rifles, loads = listOf(trued), bullets = first.libs.bullets)
        val again = ImportMerge.build(data, setOf(f.name), setOf(ImportMerge.ammoKey(a)), existing, 2000L, ids).libs.loads.single()
        assertEquals(DragModel.G1, again.dragModelOverride)
        assertEquals(listOf(BcPoint(0.6, 0.0)), again.bcPointsOverride)
        assertEquals(1.04, again.dragScaleFactor, 0.0)
        // a new BC from the other app still replaces the Skyward choice
        val changed = data.copy(ammo = listOf(a.copy(bcPoints = listOf(BcPoint(0.33, 0.0)))))
        val updated = ImportMerge.build(changed, setOf(f.name), setOf(ImportMerge.ammoKey(a)), existing, 3000L, ids).libs.loads.single()
        assertNull(updated.dragModelOverride)
    }

    // SB-08
    @Test fun capturedBulletMatchesTheLibraryFromItsNameAlone() {
        val pool = listOf(
            Bullet(id = "h", maker = "Hornady", name = "140 gr ELD Match", diameterIn = 0.264, weightGr = 140.0, bcPoints = listOf(BcPoint(0.326, 0.0))),
            Bullet(id = "g", maker = "Berger", name = "140 gr Hybrid Target", diameterIn = 0.264, weightGr = 140.0, bcPoints = listOf(BcPoint(0.311, 0.0))),
        )
        val p = CapturedProfile(key = "rifle:x", name = "x", bulletName = "Hornady 140gr ELD Match", diameterIn = 0.264, weightGr = 140.0)
        assertEquals("h", CaptureConvert.match(p, pool)?.id)
        assertNull(CaptureConvert.match(p.copy(bulletName = "Sierra 140 MatchKing"), pool))
    }

    // SB-06
    @Test fun syncKeepsOldBulletDataForAmmoSetUpHere() {
        var t = 1_000L
        val clock = { t++ }
        val a = JsonProfileStore(Files.createTempDirectory("syncA").toFile(), clock)
        val b = JsonProfileStore(Files.createTempDirectory("syncB").toFile(), clock)
        val remote = MemoryRemote()
        val lib = bullet.copy(id = "lib-1", source = "library", updatedAt = 500L)
        a.importBulletLibrary(Libraries(bullets = listOf(lib)))
        val sync = SyncEngine("test")
        sync.sync(a, remote); sync.sync(b, remote)
        // Device B sets up ammo with the library bullet; device A meanwhile gets newer data for that bullet.
        b.saveRifle(rifle); b.saveLoad(load.copy(bulletId = "lib-1", updatedAt = t++))
        a.importBulletLibrary(Libraries(bullets = listOf(lib.copy(bcPoints = listOf(BcPoint(0.30, 0.0)), updatedAt = 900L))))
        sync.sync(a, remote); sync.sync(b, remote)
        val l = b.loads(null).single()
        val used = b.libraryBullets().first { it.id == l.bulletId }
        assertEquals(listOf(BcPoint(0.26, 0.0)), used.bcPoints)
        assertEquals(listOf(BcPoint(0.30, 0.0)), b.libraryBullets().first { it.id == "lib-1" }.bcPoints)
        // and device A ends up with the same ammo once it syncs again
        sync.sync(a, remote)
        assertEquals(l.bulletId, a.loads(null).single().bulletId)
    }

    @Test fun aRemovedLibraryBulletIsRemovedOnEveryDevice() {
        var t = 1_000L
        val clock = { t++ }
        val a = JsonProfileStore(Files.createTempDirectory("rmA").toFile(), clock)
        val b = JsonProfileStore(Files.createTempDirectory("rmB").toFile(), clock)
        val remote = MemoryRemote()
        val bad = bullet.copy(id = "lib-bad", source = "library", updatedAt = 500L)
        val used = bullet.copy(id = "lib-used", name = "used", source = "library", updatedAt = 500L)
        a.importBulletLibrary(Libraries(bullets = listOf(bad, used)))
        a.saveRifle(rifle); a.saveLoad(load.copy(bulletId = "lib-used", updatedAt = t++))
        val sync = SyncEngine("test")
        sync.sync(a, remote); sync.sync(b, remote)
        assertEquals(2, b.libraryBullets().size)
        assertFalse(a.removeLibraryBullet("lib-used"))
        assertFalse(a.removeLibraryBullet("nope"))
        assertTrue(a.removeLibraryBullet("lib-bad"))
        sync.sync(a, remote); sync.sync(b, remote)
        assertEquals(listOf("lib-used"), b.libraryBullets().map { it.id })
        assertEquals(listOf("lib-used"), a.libraryBullets().map { it.id })
        assertTrue(com.longrange.dragcurve.exchange.ComponentLibrary.managed(bad.copy(collection = com.longrange.dragcurve.exchange.FactoryAmmo.COLLECTION)))
        assertFalse(com.longrange.dragcurve.exchange.ComponentLibrary.managed(bad))
    }

    private class MemoryRemote : RemoteFile {
        private val files = LinkedHashMap<String, Pair<String, Int>>()
        private var next = 0
        override fun list() = files.map { (id, f) -> RemoteMeta(id, f.second.toString(), "0") }
        override fun meta(id: String) = files[id]?.let { RemoteMeta(id, it.second.toString(), "0") }
        override fun download(id: String) = files.getValue(id).first
        override fun create(content: String): RemoteMeta { val id = "f${next++}"; files[id] = content to 1; return meta(id)!! }
        override fun update(id: String, content: String): RemoteMeta { files[id] = content to files.getValue(id).second + 1; return meta(id)!! }
        override fun delete(id: String) { files.remove(id) }
    }
}
