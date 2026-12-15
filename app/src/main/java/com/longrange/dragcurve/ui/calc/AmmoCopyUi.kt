package com.longrange.dragcurve.ui.calc

import android.app.Activity
import android.content.Intent
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.longrange.dragcurve.exchange.AmmoCopy
import com.longrange.dragcurve.exchange.EpNames
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.ProfileStore

/** "Copy to firearm…" on an ammo's ⋮ menu: puts a copy of the ammo on another firearm. */
object AmmoCopyUi {
    const val MENU_TITLE = "Copy to firearm…"

    fun start(a: Activity, store: ProfileStore, l: Load, onDone: () -> Unit) {
        val rifles = store.rifles()
        val from = rifles.firstOrNull { it.id == l.rifleId }
        val cart = EpNames.cartridgeKey(l.recipe?.cartridge?.takeIf { it.isNotBlank() } ?: from?.cartridge ?: "")
        val others = rifles.filter { it.id != l.rifleId }
            .sortedWith(compareByDescending<com.longrange.dragcurve.model.Rifle> { cart.isNotEmpty() && EpNames.cartridgeKey(it.cartridge) == cart }.thenBy { it.name.lowercase() })
        if (others.isEmpty()) {
            MaterialAlertDialogBuilder(a).setTitle("No other firearm")
                .setMessage("Add the firearm you want to shoot this ammo in first. Then use $MENU_TITLE to put a copy on it.")
                .setPositiveButton(android.R.string.ok, null).show()
            return
        }
        val labels = others.map { r -> listOf(r.name, r.cartridge).filter { it.isNotBlank() }.joinToString(" · ") }
        MaterialAlertDialogBuilder(a).setTitle("Copy \"${l.name}\" to")
            .setItems(labels.toTypedArray()) { _, i ->
                val to = others[i]
                val copy = AmmoCopy.copy(l, from, to, CalcActivity.newId("load"), store.loads(to.id))
                store.saveLoad(copy)
                onDone()
                MaterialAlertDialogBuilder(a).setTitle("Copied to ${to.name}")
                    .setMessage("\"${copy.name}\" is now on ${to.name} too. The original on ${from?.name ?: "the other firearm"} is unchanged.\n\n" +
                        "The copy starts with the zero and muzzle velocity from ${from?.name ?: "the other firearm"}, marked ⚠. " +
                        "Check both on ${to.name} and tap Save before you rely on it.")
                    .setPositiveButton("Open it") { _, _ ->
                        a.startActivity(Intent(a, LoadEditActivity::class.java).putExtra(LoadEditActivity.EXTRA_ID, copy.id).putExtra(LoadEditActivity.EXTRA_RIFLE, to.id))
                    }
                    .setNegativeButton("Later", null).show()
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }
}
