package com.longrange.dragcurve.web.screens.analysis

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.longrange.dragcurve.exchange.ComponentLibrary
import com.longrange.dragcurve.store.SafetySnapshots
import com.longrange.dragcurve.ui.calc.LoadFlags
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.InfoRow
import com.longrange.dragcurve.web.NavRow
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.ScreenFrame
import com.longrange.dragcurve.web.ScreenId
import com.longrange.dragcurve.web.Tab
import com.longrange.dragcurve.web.WebStores

internal const val LIBRARIES_TITLE = "Libraries"
internal const val BACKUP_TITLE = "Backup & sync"
internal const val ADD_FIREARM = "Add Firearm"
internal const val ADD_AMMO = "Add Ammo"
private const val BROWSE_TITLE = "Browse database"

internal const val ANDROID_ONLY =
    "The backup folder, Android's backup to your Google account and sending gear to the Coriolis base station are in the Android app, not here."

@Composable
fun MoreScreen(route: Route) = ScreenFrame(route.id.title, route) {
    AppState.rev
    LaunchedEffect(Unit) { StorageStatus.check() }
    val store = AppState.store
    val bullets = remember(AppState.rev) { store.libraryBullets() }
    val lib = bullets.count { it.collection.isEmpty() }
    val comp = bullets.count { it.collection == ComponentLibrary.COLLECTION && it.replacedBy.isEmpty() }
    Spacer(Modifier.height(8.dp))
    Group {
        NavRow(LIBRARIES_TITLE, first = true, sub = (if (comp > 0) "Component library ($comp bullets) · " else "") +
            "bullet library ${if (lib == 0) "not imported" else "($lib bullets)"}, profile databases, importing from other apps") {
            AppState.open(ScreenId.LIBRARIES)
        }
        val ammo = bullets.count { com.longrange.dragcurve.exchange.FactoryAmmo.isFactoryAmmo(it) && it.replacedBy.isEmpty() }
        if (ammo > 0) NavRow("Factory ammo", "$ammo", sub = "Rimfire ammo you buy, by cartridge, with its BC and box speed") {
            AppState.open(ScreenId.BULLET_LIBRARY, "factory" to "true")
        }
        NavRow(BACKUP_TITLE, sub = "Google Drive sync " + (if (com.longrange.dragcurve.web.DriveSync.enabled) "on" else "off") +
            ". Export everything, import files, the shared sync file and earlier copies") {
            AppState.open(ScreenId.BACKUP_SYNC)
        }
        NavRow("Settings", sub = "Text size, colours, units, how the answer is shown") { AppState.open(ScreenId.SETTINGS) }
        NavRow("Help", sub = "How do I… — short answers with a button to the right screen") { AppState.open(ScreenId.HELP) }
    }
    Header("Data in this browser")
    Group {
        NavRow("Storage", StorageStatus.label, first = true, sub = StorageStatus.text) { AppState.alert(INSTALL_TITLE, INSTALL_TEXT) }
    }
    Note("Skyward Ballistics. Your data stays in this browser on this device; nothing goes to any server.")
    EndSpace()
}

@Composable
fun HelpScreen(route: Route) = ScreenFrame(route.id.title, route) {
    AppState.rev
    LaunchedEffect(Unit) { StorageStatus.check() }
    val sel = Current.resolve(AppState.store)
    val editAmmo: Pair<String, () -> Unit>? = sel.load?.let { l ->
        "Edit \"${l.name}\"" to { AppState.open(ScreenId.LOAD_EDIT, "id" to l.id, "rifle" to l.rifleId) }
    }
    val gear: Pair<String, () -> Unit> = Tab.GEAR.title to { AppState.openTab(Tab.GEAR) }
    val libraries: Pair<String, () -> Unit> = LIBRARIES_TITLE to { AppState.open(ScreenId.LIBRARIES) }
    val backup: Pair<String, () -> Unit> = BACKUP_TITLE to { AppState.open(ScreenId.BACKUP_SYNC) }

    Header("How do I…")
    HelpCard("Add a firearm or ammo",
        "Open My gear and tap Add Firearm. Each firearm card has its own Add Ammo. The editor opens straight away: fill in what you know and tap the tick at the top to save.",
        listOf(ADD_FIREARM to { AppState.open(ScreenId.RIFLE_EDIT) }, gear))
    HelpCard("Pick a bullet or enter a BC",
        "In the ammo editor, tap Bullet. One search covers your bullet library, any other imported collections and your own bullets, each labelled with where it comes from. " +
            "No match, or no library imported? Tap \"Enter my own BC\" at the bottom and type the BC from the box.",
        listOfNotNull(editAmmo, gear))
    HelpCard("Confirm the zero",
        "Open the ammo and look at Zero (sight-in): the distance you zeroed at and, if the group sat off the aim point, how far. Tap the tick to save: that confirms the zero and the warning note on the ammo goes away.",
        listOfNotNull(editAmmo, gear))
    HelpCard("Calibrate (true) the velocity",
        "Shoot at a long distance and note the dial that really hit. On the Calculator tap \"Full solution & table\", then Calibrate. Enter the distance and what you dialled: Skyward works out the muzzle velocity that matches and can save it to the ammo.",
        listOfNotNull(
            if (sel.complete && sel.load?.let { !LoadFlags.mvNeeded(it) } == true) "Open Calibrate" to { AppState.open(ScreenId.SOLUTION, "tab" to "calibrate") } else null,
            Tab.CALCULATOR.title to { AppState.openTab(Tab.CALCULATOR) },
        ))
    HelpCard("Check my hit chance, or compare ammo",
        "Open the Analysis tab. Hit probability simulates thousands of shots at a target, using how well you know the range, the wind and your velocity, and shows what causes the misses. " +
            "TNF compare puts saved ammo, bullets at a velocity, or a velocity and BC you type in side by side, to see which drifts least in the wind.",
        listOf(Tab.ANALYSIS.title to { AppState.openTab(Tab.ANALYSIS) }))
    HelpCard("Bring in profiles from Empirical Precision",
        "In Empirical Precision: Custom Data → Back Up and Move → Prepare Backup → Share Backup, and save the file (on iPhone: Save to Files). " +
            "Then in Skyward open Libraries and import that file: Skyward keeps its own copy and opens Browse database: tick what you want and tap Import. " +
            "Import a newer backup the same way to bring those firearms and ammo up to date. This is optional.",
        listOf(libraries, BROWSE_TITLE to { AppState.open(ScreenId.PROFILE_BROWSER, "kind" to "1") }))
    HelpCard("Import a bullet library",
        "Libraries → \"Import a bullet library…\", then pick the Skyward bullet library file. It is optional: without one you can always enter the BC from the box.",
        listOf(libraries))
    HelpCard("Back up, or move to a new phone",
        "On the web, Skyward keeps your gear in this browser on this device only. Use Backup & sync → Export everything now and then, and keep the file somewhere safe " +
            "(Files, iCloud Drive or your computer). On the other phone or browser use Backup & sync → Import files… " +
            "Android's backup to your Google account and the automatic backup folder are in the Android app, not here.",
        listOf(backup))
    HelpCard(INSTALL_TITLE, INSTALL_TEXT + "\n\nThis browser: " + StorageStatus.label.lowercase() + ". " + StorageStatus.text,
        listOf(backup))
    HelpCard("Read another app's screen",
        "Reading the firearms and ammo shown in another calculator app works through an Android service, so it is in the Android app, not here. " +
            "On the web, if the other app can export a file, import that file under Libraries.",
        listOf(libraries))

    Header("How your data is kept safe")
    Note(dataSafetyPoints().joinToString("\n\n") { "•  $it" })
    Header("Getting started")
    Group {
        NavRow("Show the welcome guide again", first = true) { AppState.open(ScreenId.GUIDE) }
    }
    EndSpace()
}

private fun dataSafetyPoints(): List<String> = listOf(
    "In this browser: everything is kept in this browser's own storage on this device until you clear the website's data. Nothing is sent to any server.",
    "Home Screen: added to the Home Screen, Skyward's data is kept. Safari may clear the data of a website that is not on the Home Screen after a few weeks unused. " +
        "Here: ${StorageStatus.label.lowercase()}.",
    "Safety copies: Skyward keeps the last ${runCatching { WebStores.snapshots.keep }.getOrDefault(10)} copies in this browser — one a day, and one before every import, refresh, library removal or sync that deletes something. Restore one from Backup & sync.",
    "Backup file: Backup & sync → Export everything saves one file with all your gear, to keep in Files or iCloud Drive and import on any device.",
    "Android only: $ANDROID_ONLY",
)

@Composable
fun GuideScreen(route: Route) = ScreenFrame("Welcome to Skyward", route) {
    AppState.rev
    DisposableEffect(Unit) { onDispose { UiPrefs.setGuideDone() } }
    val store = AppState.store
    val rifles = store.rifles()
    val sel = Current.resolve(store)
    fun close() { UiPrefs.setGuideDone(); AppState.back() }
    Note("Three short steps to your first solution. You can skip this and come back to it from More → Help.")
    HelpCard("Add your firearm",
        "Its name, barrel twist, sight height and the value of one scope click.",
        listOf(ADD_FIREARM to { AppState.open(ScreenId.RIFLE_EDIT) }),
        badge = "1", done = rifles.isNotEmpty())
    val rifleId = sel.rifle?.id ?: rifles.firstOrNull()?.id
    HelpCard("Add your ammo",
        "Search for the bullet, or simply type the BC from the box. Then the muzzle velocity and the distance you zeroed at.",
        if (rifleId == null) emptyList() else listOf(ADD_AMMO to { AppState.open(ScreenId.LOAD_EDIT, "rifle" to rifleId) }),
        badge = "2", done = store.loads(null).isNotEmpty())
    HelpCard("Optional extras",
        "Bring in firearms and ammo from Empirical Precision, import a bullet library, and export a backup now and then. None of this is needed for a solution.",
        listOf(
            LIBRARIES_TITLE to { AppState.open(ScreenId.LIBRARIES) },
            BACKUP_TITLE to { AppState.open(ScreenId.BACKUP_SYNC) },
        ),
        badge = "3")
    if (!Browser.standalone && Browser.isIos) HelpCard(INSTALL_TITLE, INSTALL_TEXT, emptyList())
    ButtonPair("Skip", ::close, "Done", ::close)
    EndSpace()
}

private fun time(t: Long): String = Browser.localTime(t)

private fun counts(c: SafetySnapshots.Counts): String = listOfNotNull(
    "${c.firearms} firearm${if (c.firearms == 1) "" else "s"}", "${c.ammo} ammo",
    "${c.bullets} own bullet${if (c.bullets == 1) "" else "s"}",
    if (c.cards > 0) "${c.cards} target card${if (c.cards == 1) "" else "s"}" else null,
    if (c.library > 0) "${c.library} library bullets" else "no bullet library",
).joinToString(" · ")

@Composable
fun SnapshotsScreen(route: Route) = ScreenFrame(route.id.title, route) {
    val rev = AppState.rev
    LaunchedEffect(Unit) { StorageStatus.check() }
    val list = remember(rev) { runCatching { WebStores.snapshots.list() }.getOrDefault(emptyList()) }
    val keep = runCatching { WebStores.snapshots.keep }.getOrDefault(10)
    Note("Skyward keeps the last $keep copies of your gear in this browser: one a day, and one before every import, " +
        "Empirical refresh, bullet-library removal, and sync that deletes something. Restoring one first saves what you have now as a copy, so it can be undone.")
    Header("Copies, newest first")
    Group {
        if (list.isEmpty()) InfoRow("No copies yet", "", first = true, sub = "The first one is taken today")
        list.forEachIndexed { i, s ->
            NavRow(time(s.takenAt), first = i == 0, sub = s.reason + "\n" + counts(s.counts)) { confirmRestore(s) }
        }
        NavRow("Take a copy now") {
            AppState.busy("Taking a copy…") {
                AppState.store.safetySnapshot("Copy you took")
                AppState.changed()
            }
        }
    }
    Note("These copies stay in this browser on this device (they are not in any backup), and go if the browser clears the website's data " +
        "(here: ${StorageStatus.label.lowercase()}). For a copy that survives losing the phone, export a backup: Backup & sync → Export everything.")
    EndSpace()
}

private fun confirmRestore(s: SafetySnapshots.Info) {
    AppState.confirm("Restore this copy?",
        "${time(s.takenAt)}\n${s.reason}\n${counts(s.counts)}\n\nYour firearms, ammo, bullets, target cards, bullet library and settings go back to how they were then. " +
            "What you have now is saved as a copy first, so you can come back to it.",
        "Restore") {
        AppState.busy("Restoring…") {
            val r = runCatching { WebStores.restore(s.id) }
            AppState.changed()
            r.onSuccess { AppState.alert("Restored", "Your gear is back to the copy from ${time(s.takenAt)}. The copy taken just before restoring is at the top of the list.") }
                .onFailure { e -> AppState.alert("Couldn't restore", e.message ?: e.toString()) }
        }
    }
}
