package com.longrange.dragcurve.exchange

import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Rifle

/**
 * Copies ammo from one firearm to another. Each ammo belongs to one firearm, so switching ammo to another firearm
 * makes a copy there and leaves the original alone. The copy keeps the recipe, bullet, drag data, muzzle velocity,
 * powder temperature and zero, but the zero and muzzle velocity came from another barrel: the copy is marked
 * "zero not confirmed" and its muzzle velocity "from another firearm" until it is checked and saved.
 */
object AmmoCopy {
    /** externalIds key holding the id of the ammo this one was copied from. */
    const val COPIED_FROM = "skyward.copiedFrom"
    /** muzzleVelocitySource prefix for a muzzle velocity carried over from another firearm. */
    const val MV_FROM = "the same ammo on "
    const val MV_FROM_END = ", not measured in this barrel"

    fun mvFromOther(l: Load): Boolean = l.muzzleVelocitySource.startsWith(MV_FROM)

    fun isCopy(l: Load): Boolean = !l.externalIds[COPIED_FROM].isNullOrEmpty()

    /** The id of the original ammo, following a copy of a copy back to the first one. */
    fun originOf(l: Load): String = l.externalIds[COPIED_FROM]?.takeIf { it.isNotEmpty() } ?: l.id

    fun copy(l: Load, from: Rifle?, to: Rifle, newId: String, existingOnTarget: List<Load>, now: Long = System.currentTimeMillis()): Load {
        val fromName = from?.name?.takeIf { it.isNotBlank() } ?: "another firearm"
        val taken = existingOnTarget.map { it.name.trim().lowercase() }.toSet()
        val name = l.name.trim().let { n ->
            if (n.isEmpty() || n.lowercase() !in taken) n
            else generateSequence(1) { it + 1 }.map { i -> if (i == 1) "$n (from $fromName)" else "$n (from $fromName) $i" }
                .first { it.lowercase() !in taken }
        }
        val hasMv = l.muzzleVelocityFps >= 300
        return l.copy(
            id = newId,
            rifleId = to.id,
            name = name,
            externalRef = null,
            externalIds = l.externalIds + (COPIED_FROM to originOf(l)),
            updatedAt = now,
            zeroConfirmed = false,
            muzzleVelocitySource = if (hasMv) MV_FROM + fromName + MV_FROM_END else l.muzzleVelocitySource,
        )
    }

    /** Called when the person checks copied ammo and saves it: the muzzle velocity is now theirs for this firearm. */
    fun confirmed(l: Load): Load = if (mvFromOther(l)) l.copy(muzzleVelocitySource = "") else l

    /** True if [rifleId] already has a copy of [l] (or [l] itself, or the original it was copied from). */
    fun alreadyOn(l: Load, rifleId: String, all: List<Load>): Boolean {
        val origin = originOf(l)
        return all.any { it.rifleId == rifleId && (it.id == l.id || it.id == origin || originOf(it) == origin) }
    }
}
