package com.longrange.dragcurve.web.screens.gear

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.longrange.dragcurve.model.BarrelCare
import com.longrange.dragcurve.model.Libraries
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.model.ShotRecord
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.CustomRow
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.NavRow
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.nowMs

private val QUICK = listOf(5, 10, 20, 50)

@Composable
private fun rifleOf(route: Route, rev: Int): Rifle? {
    val id = route.arg("rifle")
    val rifle = remember(rev) { id?.let { i -> AppState.store.rifles().firstOrNull { it.id == i } } }
    LaunchedEffect(rifle == null) { if (rifle == null && AppState.top === route) AppState.back() }
    return rifle
}

@Composable
private fun HeadCard(content: @Composable () -> Unit) {
    Spacer(Modifier.height(8.dp))
    Group {
        CustomRow(first = true, padding = PaddingValues(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 16.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { content() }
        }
    }
}

@Composable
private fun WideButton(text: String, description: String = text, outlined: Boolean = false, height: Int = 56, fontSize: Int = 17, onClick: () -> Unit) {
    val m = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp).heightIn(min = height.dp).semantics { contentDescription = description }
    if (outlined) OutlinedButton(onClick = onClick, modifier = m, shape = RoundedCornerShape(28.dp)) { Text(text, fontSize = fontSize.sp) }
    else Button(onClick = onClick, modifier = m, shape = RoundedCornerShape(28.dp)) { Text(text, fontSize = fontSize.sp) }
}

@Composable
fun ShotCounterScreen(route: Route) {
    val rev = AppState.rev
    val rifle = rifleOf(route, rev)
    if (rifle == null) { GearFrame("Round count") {}; return }
    val store = AppState.store
    val all = remember(rev) { store.shotRecords(rifle.id) }
    val list = BarrelCare.rounds(all)
    val total = list.sumOf { it.count }
    val care = BarrelCare.status(all, rifle.cleanEveryRounds)

    fun add(n: Int, note: String) {
        val rec = store.saveShotRecord(ShotRecord(id = "", rifleId = rifle.id, count = n, recordedAt = nowMs(), note = note.trim()))
        AppState.changed()
        val every = store.rifles().firstOrNull { it.id == rifle.id }?.cleanEveryRounds
        val due = BarrelCare.status(store.shotRecords(rifle.id), every).due
        AppState.snack("Added ${ShotText.signed(n)} rounds at ${ShotText.time(rec.recordedAt)}" + (if (due) ". Due for a cleaning." else ""), "Undo") {
            store.deleteShotRecord(rec.id); AppState.changed()
        }
    }

    fun askExact(old: ShotRecord? = null) {
        val count = DialogField("Rounds", old?.count?.toString() ?: "", numeric = true)
        val note = DialogField("Note (optional), e.g. count when bought", old?.note ?: "")
        fieldsDialog(if (old == null) "Add an exact count" else "Change this entry",
            if (old == null) "Logged with today's date and time." else "Logged ${ShotText.time(old.recordedAt)}. The time stays the same.",
            listOf(count, note)) {
            val n = count.value.trim().toIntOrNull()
            if (n == null || n <= 0 || n > 1_000_000) { AppState.alert("Rounds", "Type a whole number of rounds, 1 or more."); return@fieldsDialog }
            if (old == null) add(n, note.value)
            else { store.saveShotRecord(old.copy(count = n, note = note.value.trim())); AppState.changed() }
        }
    }

    fun entryMenu(s: ShotRecord) {
        AppState.show(Dialog.Confirm("${ShotText.signed(s.count)} rounds",
            listOfNotNull("Logged ${ShotText.time(s.recordedAt)}", s.note.takeIf { it.isNotBlank() }).joinToString("\n"),
            yes = "Change", neutral = "Delete", onNeutral = {
                store.deleteShotRecord(s.id)
                AppState.changed()
                UndoDelete.show("Deleted ${ShotText.signed(s.count)} rounds", Libraries(shots = listOf(s)))
            }) { askExact(s) })
    }

    GearFrame("Round count", subtitle = rifle.name) {
        HeadCard {
            BigCount(ShotText.count(total), "${ShotText.count(total)} rounds fired")
            CenterLine(if (list.isEmpty()) "rounds fired. Nothing logged yet." else "rounds fired · last logged ${ShotText.time(list.maxOf { it.recordedAt })}")
            if (care.due) CenterLine("Due for a cleaning: ${ShotText.count(care.sinceCleaning)} rounds since the last", color = MaterialTheme.colorScheme.error,
                bold = true, modifier = Modifier.padding(top = 6.dp).clickable { openCleaning(rifle.id) })
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QUICK.forEach { n ->
                    Button(onClick = { add(n, "") }, modifier = Modifier.weight(1f).heightIn(min = 64.dp).semantics { contentDescription = "Add $n shots" },
                        shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text("+$n", fontSize = 20.sp, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }
            WideButton("Exact count…", outlined = true) { askExact() }
        }
        Note("Each entry is saved with the date and time you logged it, and goes with your firearm into backups and Google Drive sync.")
        Group {
            NavRow("Barrel cleaning", ShotText.count(care.sinceCleaning), first = true, sub = CleanText.navSub(care)) { openCleaning(rifle.id) }
        }

        Header("History")
        if (list.isEmpty()) Note("Tap a button above after a range session. To start from a rifle that has been shot before, use Exact count with the count so far.")
        else Group {
            var running = total
            val first = list.minOf { it.recordedAt }
            (list + BarrelCare.cleanings(all).filter { it.recordedAt >= first }).sortedByDescending { it.recordedAt }.forEachIndexed { i, s ->
                if (s.isCleaning) {
                    NavRow("Cleaned", "", first = i == 0, sub = listOfNotNull(ShotText.time(s.recordedAt), s.note.takeIf { it.isNotBlank() }).joinToString(" · ")) {
                        openCleaning(rifle.id)
                    }
                } else {
                    val after = running
                    running -= s.count
                    NavRow(ShotText.signed(s.count), "", first = i == 0, sub = listOfNotNull(ShotText.time(s.recordedAt),
                        s.note.takeIf { it.isNotBlank() }, "total ${ShotText.count(after)}").joinToString(" · ")) { entryMenu(s) }
                }
            }
        }
        EndSpace()
    }
}

@Composable
fun BarrelCleaningScreen(route: Route) {
    val rev = AppState.rev
    val rifle = rifleOf(route, rev)
    if (rifle == null) { GearFrame("Barrel cleaning") {}; return }
    val store = AppState.store
    val list = remember(rev) { store.shotRecords(rifle.id) }
    val st = BarrelCare.status(list, rifle.cleanEveryRounds)

    fun log(at: Long, note: String) {
        val rec = store.saveShotRecord(BarrelCare.cleaning(rifle.id, at, note))
        AppState.changed()
        AppState.snack("Cleaning logged ${ShotText.time(rec.recordedAt)}", "Undo") { store.deleteShotRecord(rec.id); AppState.changed() }
    }

    fun askCleaning(old: ShotRecord?) {
        val start = LocalClock.fields(old?.recordedAt ?: nowMs())
        val date = DialogField("Date (year-month-day)", LocalClock.dateText(start), hint = "2026-11-29")
        val time = DialogField("Time (hours:minutes)", LocalClock.timeText(start), hint = "17:30")
        val note = DialogField("Note (optional), e.g. copper solvent, 20 patches", old?.note ?: "")
        fieldsDialog(if (old == null) "When did you clean it?" else "Change this cleaning",
            "Rounds logged after this date and time count as rounds since cleaning.", listOf(date, time, note),
            below = {
                val at = LocalClock.parse(date.value, time.value)
                Text(at?.let { ShotText.time(it) } ?: "Type the date like 2026-11-29 and the time like 17:30.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (at == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }) {
            val at = LocalClock.parse(date.value, time.value)
                ?: return@fieldsDialog AppState.alert("Date and time", "Type the date like 2026-11-29 and the time like 17:30.")
            if (at > nowMs() + 60_000) { AppState.alert("Date and time", "Pick a date and time that has already passed."); return@fieldsDialog }
            if (old == null) log(at, note.value)
            else { store.saveShotRecord(old.copy(recordedAt = at, note = note.value.trim())); AppState.changed() }
        }
    }

    fun saveInterval(v: Int?) {
        val r = store.rifles().firstOrNull { it.id == rifle.id } ?: return
        if (r.cleanEveryRounds != v) { store.saveRifle(r.copy(cleanEveryRounds = v)); AppState.changed() }
    }

    fun askInterval() {
        val n = DialogField("Rounds, e.g. 200", rifle.cleanEveryRounds?.toString() ?: "", numeric = true)
        fieldsDialog("Clean every", "After this many rounds since the last cleaning, the firearm shows as due for a cleaning.", listOf(n),
            neutral = if (rifle.cleanEveryRounds != null) "Turn off" else null, onNeutral = { saveInterval(null) }) {
            val v = BarrelCare.interval(n.value)
            if (v == null && n.value.isNotBlank()) {
                AppState.alert("Clean every", "Type a whole number of rounds from 1 to 100,000, or leave it empty for no reminder."); return@fieldsDialog
            }
            saveInterval(v)
        }
    }

    fun entryMenu(c: ShotRecord) {
        AppState.show(Dialog.Confirm("Cleaned",
            listOfNotNull("Logged for ${ShotText.time(c.recordedAt)}", c.note.takeIf { it.isNotBlank() }).joinToString("\n"),
            yes = "Change", neutral = "Delete", onNeutral = {
                store.deleteShotRecord(c.id)
                AppState.changed()
                UndoDelete.show("Deleted the cleaning of ${CleanText.day(c.recordedAt)}", Libraries(shots = listOf(c)))
            }) { askCleaning(c) })
    }

    GearFrame("Barrel cleaning", subtitle = rifle.name) {
        HeadCard {
            BigCount(ShotText.count(st.sinceCleaning), "${ShotText.count(st.sinceCleaning)} rounds since the last cleaning",
                color = if (st.due) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            CenterLine(st.lastCleaned?.let { "rounds since the last cleaning, ${ShotText.time(it.recordedAt)}" } ?: "rounds fired. No cleaning logged yet.")
            CleanText.status(st)?.let { s ->
                CenterLine(s, color = if (st.due) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, bold = st.due,
                    modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(8.dp))
            WideButton("Cleaned now", description = "Log a cleaning now", height = 64, fontSize = 18) { log(nowMs(), "") }
            WideButton("Cleaned earlier…", outlined = true) { askCleaning(null) }
        }
        Note("Rounds since cleaning counts the rounds in this firearm's round count logged after the latest cleaning. " +
            "Each cleaning is saved with its date and time, and goes with your firearm into backups and Google Drive sync.")

        Header("Reminder")
        Group {
            NavRow("Clean every", rifle.cleanEveryRounds?.let { "${ShotText.count(it)} rounds" } ?: "Off", first = true,
                sub = "Shows when the barrel is due for a cleaning") { askInterval() }
        }

        val cleans = BarrelCare.cleanings(list).sortedByDescending { it.recordedAt }
        Header(if (cleans.isEmpty()) "History" else "History · cleaned ${CleanText.times(cleans.size)}")
        if (cleans.isEmpty()) Note("Tap Cleaned now after you clean the barrel. If you cleaned it before today, use Cleaned earlier with the date and time.")
        else Group {
            cleans.forEachIndexed { i, c ->
                val before = BarrelCare.roundsBefore(list, c)
                NavRow("Cleaned", "", first = i == 0, sub = listOfNotNull(ShotText.time(c.recordedAt),
                    c.note.takeIf { it.isNotBlank() }, "${ShotText.count(before)} rounds before").joinToString(" · ")) { entryMenu(c) }
            }
        }
        EndSpace()
    }
}
