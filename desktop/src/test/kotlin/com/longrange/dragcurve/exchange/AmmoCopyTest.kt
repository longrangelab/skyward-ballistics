package com.longrange.dragcurve.exchange

import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Recipe
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.store.JsonProfileStore
import com.longrange.dragcurve.ui.calc.LoadFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AmmoCopyTest {
    private val a = Rifle(id = "ra", name = "Bergara", cartridge = "6.5 Creedmoor")
    private val b = Rifle(id = "rb", name = "Tikka", cartridge = "6.5 Creedmoor")
    private val load = Load(
        id = "l1", rifleId = "ra", name = "140 ELD-M H4350", bulletId = "b1", muzzleVelocityFps = 2710.0,
        zeroRangeYd = 100.0, zeroHeightIn = 0.3, externalRef = "ep:xyz",
        recipe = Recipe(cartridge = "6.5 Creedmoor", powder = "H4350", chargeGr = 41.5),
    )

    @Test fun copyKeepsDataAndFlagsZeroAndMv() {
        val c = AmmoCopy.copy(load, a, b, "new", emptyList(), now = 5)
        assertEquals("new", c.id)
        assertEquals("rb", c.rifleId)
        assertEquals(load.name, c.name)
        assertEquals(load.recipe, c.recipe)
        assertEquals(2710.0, c.muzzleVelocityFps, 0.0)
        assertEquals(0.3, c.zeroHeightIn, 0.0)
        assertNull(c.externalRef)
        assertFalse(c.zeroConfirmed)
        assertTrue(AmmoCopy.isCopy(c))
        assertTrue(AmmoCopy.mvFromOther(c))
        assertTrue(LoadFlags.MV_OTHER_FIREARM in LoadFlags.list(c))
        assertTrue(LoadFlags.ZERO in LoadFlags.list(c))
    }

    @Test fun confirmClearsMvFlag() {
        val c = AmmoCopy.confirmed(AmmoCopy.copy(load, a, b, "new", emptyList()).copy(zeroConfirmed = true))
        assertTrue(LoadFlags.list(c).isEmpty())
    }

    @Test fun nameClashGetsSuffix() {
        val clash = load.copy(id = "x", rifleId = "rb")
        assertEquals("140 ELD-M H4350 (from Bergara)", AmmoCopy.copy(load, a, b, "new", listOf(clash)).name)
    }

    @Test fun copyOfCopyPointsAtOriginal() {
        val c1 = AmmoCopy.copy(load, a, b, "c1", emptyList())
        val c2 = AmmoCopy.copy(c1, b, a.copy(id = "rc"), "c2", emptyList())
        assertEquals("l1", AmmoCopy.originOf(c2))
        assertTrue(AmmoCopy.alreadyOn(c2, "ra", listOf(load, c1, c2)))
    }

    @Test fun myAmmoSourceListsOtherFirearmsAmmoAndCopies() {
        val dir = Files.createTempDirectory("skyward-test").toFile()
        try {
            val store = JsonProfileStore(dir)
            store.saveRifle(a); store.saveRifle(b)
            val bullet = store.saveUserBullet(Bullet(id = "b1", name = "140 ELD-M", diameterIn = 0.264, weightGr = 140.0))
            store.saveLoad(load.copy(bulletId = bullet.id))

            assertTrue(MyAmmoSource.entries(store, null).isEmpty())
            assertTrue(MyAmmoSource.entries(store, "ra").isEmpty())
            val entries = MyAmmoSource.entries(store, "rb")
            assertEquals(1, entries.size)
            assertTrue(ProfileBrowser.fits(entries[0], b))

            var n = 0
            val rep = MyAmmoSource.import(store, BrowsePick(entries, targetRifleId = "rb")) { "copy${n++}" }
            assertEquals(1, rep.added)
            assertEquals(1, store.loads("ra").size)
            val copied = store.loads("rb").single()
            assertEquals("copy0", copied.id)
            assertFalse(copied.zeroConfirmed)
            assertTrue(MyAmmoSource.entries(store, "rb").isEmpty())
            assertEquals(1, MyAmmoSource.import(store, BrowsePick(entries, targetRifleId = "rb")).skipped)
        } finally {
            dir.deleteRecursively()
        }
    }
}
