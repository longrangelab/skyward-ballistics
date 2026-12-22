package com.longrange.dragcurve.web.screens.gear

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.longrange.dragcurve.model.AngleUnit
import com.longrange.dragcurve.model.BarrelCare
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.model.TwistDirection
import com.longrange.dragcurve.ui.calc.Quantity
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.ChoiceRow
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.NavRow
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.NumberRow
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.TextRow
import com.longrange.dragcurve.web.ToolbarText

private class RifleDraft(val isNew: Boolean, start: Rifle) {
    var draft by mutableStateOf(start)
    val initial = start
}

private val UNITS = listOf(AngleUnit.MIL, AngleUnit.MOA, AngleUnit.IPHY)
private val UNIT_NAMES = listOf("MIL", "MOA", "IPHY (in per 100 yd)")

private fun defaultClick(u: AngleUnit): Double = if (u == AngleUnit.MIL) 0.1 else 0.25

/** A click value is a property of the scope: only the untouched default follows a change of unit. */
private fun switchedClick(from: AngleUnit, to: AngleUnit, cur: Double): Double =
    if (cur == defaultClick(from)) defaultClick(to) else cur

@Composable
fun RifleEditScreen(route: Route) {
    val st = routeState(route) {
        val existing = route.arg("id")?.let { i -> AppState.store.rifles().firstOrNull { it.id == i } }
        RifleDraft(existing == null, existing ?: Rifle(id = newId("rifle"), name = ""))
    }
    val r = st.draft
    val rev = AppState.rev
    fun set(f: Rifle.() -> Rifle) { st.draft = st.draft.f() }

    fun save() {
        val store = AppState.store
        val saved = store.rifles().firstOrNull { it.id == st.draft.id }
        val out = st.draft.copy(name = st.draft.name.trim(), cartridge = st.draft.cartridge.trim(), cleanEveryRounds = if (saved != null) saved.cleanEveryRounds else st.draft.cleanEveryRounds)
        when {
            out.name.isEmpty() -> return AppState.alert("Missing name", "Give the firearm a profile name.")
            out.twistIn <= 0 -> return AppState.alert("Barrel twist", "Enter the barrel twist (inches per turn).")
            out.elevationClick <= 0 || out.windageClick <= 0 -> return AppState.alert("Click value", "Click values must be greater than 0.")
        }
        store.saveRifle(out)
        if (store.selection().first == null) store.saveSelection(out.id, null)
        AppState.changed()
        AppState.back()
    }

    GearFrame(if (st.isNew) "Add Firearm" else "Edit Firearm", onBack = { leaveEditor(st.draft != st.initial) },
        actions = { ToolbarText("Save") { save() } }) {
        Header("Name")
        Group { TextRow(null, r.name, { v -> set { copy(name = v) } }, first = true, hint = "Firearm name") }

        Header("Firearm Data")
        Group {
            NumberRow("Barrel Twist", Quantity.BULLET_LENGTH, r.twistIn, { v -> if (v != null && v > 0) set { copy(twistIn = v) } },
                first = true, decimals = 2, sub = "Inches for one full turn of the rifling, e.g. 8")
            ChoiceRow("Twist Direction", listOf("Right", "Left"), if (r.twistDirection == TwistDirection.LEFT) 1 else 0, { i ->
                set { copy(twistDirection = if (i == 1) TwistDirection.LEFT else TwistDirection.RIGHT) }
            })
            NumberRow("Sight Height", Quantity.LENGTH, r.sightHeightIn, { v -> if (v != null && v >= 0) set { copy(sightHeightIn = v) } },
                sub = "Centre of the scope above the centre of the barrel")
            NumberRow("Sight Offset", Quantity.LENGTH, r.sightOffsetIn, { v -> if (v != null) set { copy(sightOffsetIn = v) } },
                signed = true, sub = "Usually 0. + when the scope sits right of the barrel")
            NumberRow("Barrel Length", Quantity.BULLET_LENGTH, r.barrelLengthIn, { v -> set { copy(barrelLengthIn = v?.takeIf { it > 0 }) } },
                decimals = 1, hint = "optional")
            TextRow("Cartridge", r.cartridge, { v -> set { copy(cartridge = v) } }, hint = "optional, e.g. 6.5 Creedmoor")
        }

        Header("Scope Adjustments")
        Group {
            ChoiceRow("Elevation Unit", UNIT_NAMES, UNITS.indexOf(r.elevationUnit), { i ->
                val u = UNITS[i]
                set { copy(elevationUnit = u, elevationClick = switchedClick(elevationUnit, u, elevationClick)) }
            }, first = true)
            NumberRow("Elevation Click", Quantity.PLAIN, r.elevationClick, { v -> if (v != null && v > 0) set { copy(elevationClick = v) } },
                decimals = 4, sub = "turret value per click, e.g. 0.1 MIL, 0.25 MOA")
            ChoiceRow("Windage Unit", UNIT_NAMES, UNITS.indexOf(r.windageUnit), { i ->
                val u = UNITS[i]
                set { copy(windageUnit = u, windageClick = switchedClick(windageUnit, u, windageClick)) }
            })
            NumberRow("Windage Click", Quantity.PLAIN, r.windageClick, { v -> if (v != null && v > 0) set { copy(windageClick = v) } }, decimals = 4)
        }

        Header("Scope correction (optional)")
        Group {
            NumberRow("Elevation Correction", Quantity.PLAIN, r.elevationCorrection, { v -> if (v != null && v > 0) set { copy(elevationCorrection = v) } },
                first = true, decimals = 4)
            NumberRow("Windage Correction", Quantity.PLAIN, r.windageCorrection, { v -> if (v != null && v > 0) set { copy(windageCorrection = v) } }, decimals = 4)
        }
        Note("Correction factors multiply the calculated adjustment (dial value and clicks) to compensate for scope inaccuracies. Use 1.0 unless you know your scope tracks differently.")

        if (!st.isNew) {
            val list = remember(rev) { AppState.store.shotRecords(r.id) }
            val every = remember(rev) { AppState.store.rifles().firstOrNull { it.id == r.id }?.cleanEveryRounds }
            Header("Round count")
            Group {
                NavRow("Round count", ShotText.count(list.sumOf { it.count }), first = true,
                    sub = ShotText.summary(list)?.substringAfter(" · ")?.replaceFirstChar { it.uppercase() } ?: "Log the rounds you fire, with the date and time") {
                    openRoundCount(r.id)
                }
                val care = BarrelCare.status(list, every)
                NavRow("Barrel cleaning", ShotText.count(care.sinceCleaning), sub = CleanText.navSub(care)) { openCleaning(r.id) }
            }
        }

        Header("Notes")
        Group { TextRow(null, r.notes, { v -> set { copy(notes = v) } }, first = true, hint = "Notes", multiline = true) }
        if (isEmpirical(r.externalRef)) Note("Linked to Empirical Precision. A refresh from the backup may overwrite edits to the name, twist, sight height, barrel length and cartridge.")
        EndSpace()
    }
}
