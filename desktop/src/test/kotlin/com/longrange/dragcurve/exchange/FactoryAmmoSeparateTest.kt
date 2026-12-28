package com.longrange.dragcurve.exchange

import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.DragModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FactoryAmmoSeparateTest {
    private fun ammo(id: String, cartridge: String) = Bullet(
        id = "fa-$id", name = id, diameterIn = 0.223, weightGr = 40.0, dragModel = DragModel.RA4, bcPoints = listOf(BcPoint(0.1, 0.0)),
        caliber = cartridge, category = FactoryAmmo.CATEGORY, source = "library", collection = FactoryAmmo.COLLECTION,
    )
    private val bullet = Bullet(id = "b1", name = "140 ELD-M", diameterIn = 0.264, weightGr = 140.0, dragModel = DragModel.G7, source = "library")

    @Test fun theSameCartridgeMatchesHoweverItIsWritten() {
        listOf(".22 LR", "22LR", "22 lr", "22 Long Rifle", ".22 L.R.", "Ruger 10/22 .22 LR", "CZ 457 (22 LR)").forEach {
            assertTrue(it, FactoryAmmo.fits(".22 LR", it))
        }
        assertTrue(FactoryAmmo.fits(".22 WMR", "22 Win Mag"))
        assertTrue(FactoryAmmo.fits(".22 WMR", ".22 Magnum"))
        assertTrue(FactoryAmmo.fits(".22 WMR", "22 Winchester Magnum Rimfire"))
        assertTrue(FactoryAmmo.fits(".17 HMR", "17 HMR"))
        assertTrue(FactoryAmmo.fits(".17 HM2", "17 Mach 2"))
        assertTrue(FactoryAmmo.fits(".17 WSM", ".17 Win Super Mag"))
    }

    @Test fun otherCartridgesDoNotMatch() {
        assertFalse(FactoryAmmo.fits(".22 Long", "22 Long Rifle"))
        assertFalse(FactoryAmmo.fits(".22 Short", ".22 LR"))
        assertFalse(FactoryAmmo.fits(".22 LR", ".22 WMR"))
        assertFalse(FactoryAmmo.fits(".17 HM2", ".17 HMR"))
        assertFalse(FactoryAmmo.fits(".22 LR", "22-250 Rem"))
        assertFalse(FactoryAmmo.fits(".22 LR", ".223 Rem"))
        assertFalse(FactoryAmmo.fits(".22 LR", "6.5 Creedmoor"))
        assertFalse(FactoryAmmo.fits(".22 LR", ""))
    }

    @Test fun factoryAmmoIsKeptApartFromBullets() {
        val all = listOf(bullet, ammo("a", ".22 LR"), ammo("b", ".17 HMR"))
        assertEquals(listOf("b1"), FactoryAmmo.bulletsOnly(all).map { it.id })
        assertEquals(listOf("fa-a", "fa-b"), FactoryAmmo.only(all).map { it.id })
        // A copy of factory ammo in My bullets keeps its category; it must stay with your bullets.
        val mine = com.longrange.dragcurve.ui.calc.BulletBook.copyOf(ammo("a", ".22 LR"), "u1", emptyList())
        assertEquals(listOf("b1", "u1"), FactoryAmmo.bulletsOnly(all + mine).map { it.id })
    }

    @Test fun theListOpensOnTheFirearmsCartridge() {
        val all = listOf(ammo("a", ".22 LR"), ammo("b", ".22 LR"), ammo("c", ".17 HMR"), ammo("d", ".22 WMR"), ammo("e", ".22 WMR"), ammo("f", ".22 WMR"))
        assertEquals(listOf(".22 WMR", ".22 LR", ".17 HMR"), FactoryAmmo.cartridges(all))
        assertEquals(".22 LR", FactoryAmmo.cartridgeFor(all, "Ruger 10/22, 22 Long Rifle"))
        assertNull(FactoryAmmo.cartridgeFor(all, "6.5 Creedmoor"))
        assertEquals(listOf("fa-c"), all.filter { FactoryAmmo.inCartridge(it, "17 HMR") }.map { it.id })
        assertEquals(6, all.count { FactoryAmmo.inCartridge(it, null) })
    }

    @Test fun theAmmoNameFollowsANewPickUnlessYouChangedIt() {
        val hv = ammo("Aguila 22 LR HIGH VELOCITY", ".22 LR")
        val hp = ammo("Aguila 22 LR HOLLOW POINT", ".22 LR")
        val search = com.longrange.dragcurve.ui.calc.BulletSearch
        assertEquals("Aguila 22 LR HOLLOW POINT", search.nameAfterPick("", null, hp))
        assertEquals("Aguila 22 LR HOLLOW POINT", search.nameAfterPick("Aguila 22 LR HIGH VELOCITY", hv, hp))
        assertEquals("My squirrel ammo", search.nameAfterPick("My squirrel ammo", hv, hp))
    }

    @Test fun aFirearmWithNoCartridgeIsMatchedByItsName() {
        val all = listOf(ammo("a", ".22 LR"), ammo("c", ".17 HMR"))
        val named = com.longrange.dragcurve.model.Rifle(id = "r", name = "22lr")
        assertEquals(".22 LR", FactoryAmmo.cartridgeFor(all, FactoryAmmo.firearmCartridge(named)))
        assertEquals(".17 HMR", FactoryAmmo.cartridgeFor(all, FactoryAmmo.firearmCartridge(named.copy(cartridge = ".17 HMR"))))
        assertEquals("", FactoryAmmo.firearmCartridge(null))
    }
}
