package com.longrange.dragcurve.web.screens.gear

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.exchange.EmpiricalLink
import com.longrange.dragcurve.model.BarrelCare
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.ui.calc.BcSelection
import com.longrange.dragcurve.ui.calc.LoadFlags
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.ui.calc.RifleText
import com.longrange.dragcurve.ui.calc.Units
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.Icons
import com.longrange.dragcurve.web.NavRow
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.ScreenFrame
import com.longrange.dragcurve.web.ScreenId
import com.longrange.dragcurve.web.Tab

const val BROWSE_TITLE = "Browse database"

fun isEmpirical(ref: String?) = ref?.startsWith(EmpiricalLink.PREFIX) == true

fun openProfileBrowser(ammoFor: String? = null) {
    if (ammoFor == null) AppState.open(ScreenId.PROFILE_BROWSER, "kind" to "1")
    else AppState.open(ScreenId.PROFILE_BROWSER, "kind" to "0", "rifle" to ammoFor)
}

fun editFirearm(id: String?) = AppState.open(ScreenId.RIFLE_EDIT, "id" to id)
fun addAmmo(rifleId: String) = AppState.open(ScreenId.LOAD_EDIT, "rifle" to rifleId)
fun editAmmo(l: Load) = AppState.open(ScreenId.LOAD_EDIT, "id" to l.id, "rifle" to l.rifleId)
fun openRoundCount(rifleId: String) = AppState.open(ScreenId.SHOT_COUNTER, "rifle" to rifleId)
fun openCleaning(rifleId: String) = AppState.open(ScreenId.BARREL_CLEANING, "rifle" to rifleId)

fun duplicateFirearm(r: Rifle) {
    val store = AppState.store
    val copy = r.copy(id = newId("rifle"), name = r.name + " copy", externalRef = null)
    store.saveRifle(copy)
    store.loads(r.id).forEach { store.saveLoad(it.copy(id = newId("load"), rifleId = copy.id, externalRef = null)) }
    AppState.changed()
}

fun duplicateAmmo(l: Load) {
    AppState.store.saveLoad(l.copy(id = newId("load"), name = l.name + " copy", externalRef = null))
    AppState.changed()
}

fun ammoSubtitle(l: Load, withBulletFlag: Boolean, tnf: Boolean): String {
    val b = AppState.store.bullet(l.bulletId)
    val s = AppState.settings
    val mv = Num.trim(Units.toDisplay(Quantity.VELOCITY, l.muzzleVelocityFps, s), 0) + " " + Units.label(Quantity.VELOCITY, s)
    val t = if (tnf) AmmoTnf.get(l, b)?.let { AmmoTnf.short(it) } else null
    return listOfNotNull(if (withBulletFlag) LoadFlags.text(l, b) else LoadFlags.text(l), BcSelection.summary(l, b),
        mv.takeIf { !LoadFlags.mvNeeded(l) }, t).joinToString(" · ")
}

@Composable
fun GearScreen(route: Route) {
    val rev = AppState.rev
    val tnfReady = AmmoTnf.ready
    val store = AppState.store
    val rifles = remember(rev) { store.rifles() }
    val sel = remember(rev) { store.selection() }
    val myBullets = remember(rev) { store.userBullets().size }

    ScreenFrame(Tab.GEAR.title, route, actions = { BrowseAction { openProfileBrowser() } }) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp)) {
            Button(onClick = { editFirearm(null) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(26.dp)) {
                Icon(Icons.add, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add Firearm", style = MaterialTheme.typography.titleSmall)
            }
        }

        Header("Firearms")
        if (rifles.isEmpty()) {
            Note("You have no firearms yet. Tap \"Add Firearm\" to set up your first one, then add the ammo you shoot in it.")
            TextLink("or browse a database") { openProfileBrowser() }
        }
        rifles.forEach { r ->
            androidx.compose.runtime.key(r.id) {
                FirearmCard(r, remember(rev) { store.loads(r.id) }, r.id == sel.first, sel.second, rev, tnfReady)
            }
        }

        Header("My bullets")
        Group {
            NavRow("My bullets", "$myBullets", first = true, sub = "Bullets you entered yourself, with their BCs") {
                AppState.open(ScreenId.BULLET_LIBRARY, "filter" to "2")
            }
        }
        Note("A tick marks what the Calculator is using. Tap a firearm or ammo to change it; the three dots for more.")
        EndSpace()
    }
}

private fun use(rifleId: String, loadId: String?) {
    AppState.store.saveSelection(rifleId, loadId)
    RecentGear.used(rifleId, loadId)
    AppState.changed()
    AppState.openTab(Tab.CALCULATOR)
}

@Composable
@Suppress("UNUSED_PARAMETER")
private fun FirearmCard(r: Rifle, loads: List<Load>, selected: Boolean, selL: String?, rev: Int, tnfReady: Int) {
    Card(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth()) {
            ProfileRow(
                r.name, RifleText.subtitle(r) + " · ${loads.size} ammo", tag = if (isEmpirical(r.externalRef)) "Empirical" else null,
                selected = selected, big = true,
                menu = listOf(
                    "Edit" to { editFirearm(r.id) },
                    "Use on the Calculator" to { use(r.id, if (selected) selL else loads.firstOrNull()?.id) },
                    "Add Ammo" to { addAmmo(r.id) },
                    "Round count" to { openRoundCount(r.id) },
                    "$BROWSE_TITLE (ammo)" to { openProfileBrowser(r.id) },
                    "Duplicate" to { duplicateFirearm(r) },
                    "Delete" to { UndoDelete.deleteFirearm(r.id) },
                ),
            ) { editFirearm(r.id) }
            RoundsRow(r, rev)
            loads.forEach { l ->
                CardDivider(40.dp)
                ProfileRow(
                    l.name, ammoSubtitle(l, withBulletFlag = false, tnf = true), tag = if (isEmpirical(l.externalRef)) "Empirical" else null,
                    selected = selected && l.id == selL, big = false, indent = 24.dp,
                    menu = listOf(
                        "Edit" to { editAmmo(l) },
                        "Use on the Calculator" to { use(r.id, l.id) },
                        "Duplicate" to { duplicateAmmo(l) },
                        "Delete" to { UndoDelete.deleteAmmo(l.id) },
                    ),
                ) { editAmmo(l) }
            }
            CardDivider(40.dp)
            Text("+  Add Ammo",
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { addAmmo(r.id) }.semantics { contentDescription = "Add ammo for ${r.name}" }
                    .padding(start = 40.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
private fun RoundsRow(r: Rifle, rev: Int) {
    val list = remember(rev, r.id) { AppState.store.shotRecords(r.id) }
    val text = listOfNotNull(ShotText.summary(list) ?: "No rounds logged",
        CleanText.line(BarrelCare.status(list, r.cleanEveryRounds))?.replaceFirstChar { it.uppercase() }).joinToString("\n")
    Row(
        Modifier.fillMaxWidth().clickable { openRoundCount(r.id) }.padding(start = 56.dp, end = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { openRoundCount(r.id) }, modifier = Modifier.semantics { contentDescription = "Count shots for ${r.name}" }) {
            Text("Count shots")
        }
    }
}

@Composable
private fun CardDivider(indent: Dp) =
    HorizontalDivider(Modifier.padding(start = indent, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
