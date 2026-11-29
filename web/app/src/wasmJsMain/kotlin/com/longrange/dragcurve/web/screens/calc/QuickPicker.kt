package com.longrange.dragcurve.web.screens.calc

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.ui.calc.BcSelection
import com.longrange.dragcurve.ui.calc.LoadFlags
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.RifleText
import com.longrange.dragcurve.ui.calc.Units
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.Icons
import com.longrange.dragcurve.web.ScreenId
import com.longrange.dragcurve.web.SafeArea

internal object QuickPicker {
    private class Item(val title: String, val sub: String, val selected: Boolean, val onClick: () -> Unit)

    fun selectRifle(rifleId: String) {
        val store = AppState.store
        val (curR, curL) = store.selection()
        val loads = store.loads(rifleId)
        val loadId = if (rifleId == curR && loads.any { it.id == curL }) curL
            else Recents.order(loads.map { it.id }, RecentGear.loads()).firstOrNull()
        store.saveSelection(rifleId, loadId)
        RecentGear.used(rifleId, loadId)
        AppState.changed()
    }

    fun selectAmmo(rifleId: String, loadId: String) {
        AppState.store.saveSelection(rifleId, loadId)
        RecentGear.used(rifleId, loadId)
        AppState.changed()
    }

    fun firearm() {
        val store = AppState.store
        val rifles = store.rifles()
        if (rifles.isEmpty()) { AppState.open(ScreenId.RIFLE_EDIT); return }
        val curR = store.selection().first
        val byId = rifles.associateBy { it.id }
        val items = Recents.order(rifles.map { it.id }, RecentGear.rifles()).mapNotNull { byId[it] }.map { r ->
            val n = store.loads(r.id).size
            Item(r.name, RifleText.subtitle(r) + " · $n ammo", r.id == curR) { selectRifle(r.id) }
        }
        sheet("Firearm", items, listOf(
            "All firearms…" to {
                AppState.open(ScreenId.RIFLES, "pick" to "true", onResult = { id -> if (id != null && store.rifles().any { it.id == id }) selectRifle(id) })
            },
            "Add Firearm" to { AppState.open(ScreenId.RIFLE_EDIT) },
        ))
    }

    fun ammo(rifleId: String) {
        val store = AppState.store
        val loads = store.loads(rifleId)
        if (loads.isEmpty()) { AppState.open(ScreenId.LOAD_EDIT, "rifle" to rifleId); return }
        val cur = store.selection().second
        val byId = loads.associateBy { it.id }
        val st = AppState.settings
        val rifleName = store.rifles().firstOrNull { it.id == rifleId }?.name.orEmpty()
        val items = Recents.order(loads.map { it.id }, RecentGear.loads()).mapNotNull { byId[it] }.map { l ->
            val b = store.bullet(l.bulletId)
            val mv = Num.trim(Units.toDisplay(Quantity.VELOCITY, l.muzzleVelocityFps, st), 0) + " " + Units.label(Quantity.VELOCITY, st)
            val sub = listOfNotNull(LoadFlags.text(l), BcSelection.summary(l, b), mv.takeIf { !LoadFlags.mvNeeded(l) }).joinToString(" · ")
            Item(l.name, sub, l.id == cur) { selectAmmo(rifleId, l.id) }
        }
        sheet("Ammo for $rifleName", items, listOf(
            "All ammo…" to {
                AppState.open(ScreenId.LOADS, "rifle" to rifleId, "pick" to "true", onResult = { id ->
                    if (id != null && store.loads(rifleId).any { it.id == id }) selectAmmo(rifleId, id)
                })
            },
            "Add Ammo" to { AppState.open(ScreenId.LOAD_EDIT, "rifle" to rifleId) },
        ))
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun sheet(title: String, items: List<Item>, actions: List<Pair<String, () -> Unit>>) {
        lateinit var d: Dialog
        d = Dialog.Custom {
            val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(onDismissRequest = { AppState.dismiss(d) }, sheetState = state,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp + SafeArea.bottom)) {
                    Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                    items.forEach { item -> PickRow(item.title, item.sub, item.selected) { AppState.dismiss(d); item.onClick() } }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    actions.forEach { (label, go) ->
                        Text(label, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button) { AppState.dismiss(d); go() }
                                .padding(horizontal = 20.dp, vertical = 18.dp))
                    }
                }
            }
        }
        AppState.show(d)
    }

    @Composable
    private fun PickRow(title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick)
                .semantics { this.selected = selected }.padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected) Icon(Icons.check, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(start = 8.dp).size(26.dp))
            else Spacer(Modifier.padding(start = 8.dp).size(26.dp))
        }
    }
}
