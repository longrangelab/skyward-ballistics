package com.longrange.dragcurve.web.screens.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.longrange.dragcurve.exchange.ComponentLibrary
import com.longrange.dragcurve.exchange.LibraryIngest
import com.longrange.dragcurve.exchange.ProfileBrowser
import com.longrange.dragcurve.exchange.SharedIntake
import com.longrange.dragcurve.model.LibraryKind
import com.longrange.dragcurve.model.ProfileSource
import com.longrange.dragcurve.sync.SharedFileSync
import com.longrange.dragcurve.sync.SyncFile
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.BigButton
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.CustomRow
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.InfoRow
import com.longrange.dragcurve.web.NavRow
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.ScreenFrame
import com.longrange.dragcurve.web.ScreenId
import com.longrange.dragcurve.web.SwitchRow
import com.longrange.dragcurve.web.WebStores

@Composable
fun LibrariesScreen(route: Route) {
    @Suppress("UNUSED_VARIABLE") val rev = AppState.rev
    LaunchedEffect(Unit) { ComponentWeb.checkIfDue() }
    ScreenFrame(route.id.title, route) {
        ComponentLibrarySection()
        BulletLibrariesSection()
        DatabasesSection()

        Header("From other apps")
        Group {
            NavRow("Import from another calculator app", first = true,
                sub = "In the Android app: reads the firearms and ammo in another calculator app on the phone, without changing it, for you to review and import") {
                AppState.open(ScreenId.IMPORT_FROM_APP)
            }
        }

        Header("Profiles and backups")
        Group {
            NavRow("Import files…", first = true, sub = importSub()) { FileFlows.importFiles() }
            NavRow("Export everything (backup)", "all", sub = "Firearms, ammo, your bullets, the bullet library, target cards and round counts in one file") {
                FileFlows.export(LibraryKind.MASTER)
            }
            NavRow("More export and backup options", sub = "Chosen parts, firearms, ammo or bullets alone, and the shared sync file") { AppState.open(ScreenId.BACKUP_SYNC) }
        }
        EndSpace()
    }
}

private fun importSub(): String =
    "One file, or a .zip of several: " + FileFlows.formats.filter { it.importKinds.isNotEmpty() }.joinToString { it.displayName }

@Composable
private fun ComponentLibrarySection() {
    val s = ComponentWeb.status()
    Header("Component library")
    Group {
        if (!s.installed) {
            NavRow("Download the component library", first = true, sub = "Free from Empirical Precision: about 2,200 bullets with G7 BCs, about 250 factory rimfire ammo with RA4 BCs, plus powders, primers, " +
                "case makers and cartridge names for reloading recipes. About 2 MB.") {
                ComponentWeb.setAutoUpdate(true)
                ComponentWeb.download()
            }
        } else {
            NavRow(ComponentLibrary.TITLE, "${s.bullets}", first = true, sub = s.counts +
                (if (s.updatedAt > 0) "\nUpdated " + Browser.localDate(s.updatedAt) else "") +
                (if (s.checkedAt > 0) " · checked " + Browser.localDate(s.checkedAt) else "") + " · tap to browse the bullets") {
                AppState.open(ScreenId.BULLET_LIBRARY, "filter" to "1", "query" to ComponentLibrary.COLLECTION)
            }
            if (s.factoryAmmo > 0) NavRow("Factory ammo", "${s.factoryAmmo}", sub = "Rimfire ammo from Empirical Precision's rimfire database, each listed as its own bullet with its RA4 BC and box speed. Search by cartridge (22lr) or brand · tap to browse") {
                AppState.open(ScreenId.BULLET_LIBRARY, "filter" to "1", "query" to com.longrange.dragcurve.exchange.FactoryAmmo.COLLECTION)
            }
            SwitchRow("Update automatically", s.autoUpdate, { on -> ComponentWeb.setAutoUpdate(on) },
                sub = "About once a week, when you open this screen and there is a newer copy. Ammo you have set up never changes without you.")
            NavRow("Check for an update now", sub = if (s.lastError.isNotEmpty()) "Last check failed: ${s.lastError}" else null) { ComponentWeb.download() }
            NavRow("Remove the component library") {
                AppState.confirm("Remove the component library?", "Its bullets and the powder, primer, case and cartridge names are removed from this device. Names already in your recipes stay. " +
                    "You can download it again later, and a safety copy is kept.", "Remove", danger = true) {
                    if (!ComponentWeb.remove())
                        AppState.alert("Library in use", "Some ammo uses a bullet from the component library. Change or delete that ammo (or copy the bullet to My bullets and pick the copy) first.")
                }
            }
        }
    }
    Note(ComponentLibrary.CREDIT)
}

@Composable
private fun BulletLibrariesSection() {
    val store = AppState.store
    Header("Bullet libraries")
    Note("Each library is kept apart and labelled with where it came from. When the same bullet is in several, " +
        "the bullet list shows it once with the best data first (your own, then a drag curve, then several BCs, then one BC); press and hold it to choose another source. " +
        "Ammo keeps the bullet data it was set up with: when a library update changes that bullet, the ammo says newer data is available and you switch when you are ready. " +
        "A library that some ammo uses can't be removed.")
    val library = store.libraryBullets().filter { it.replacedBy.isEmpty() && it.collection != ComponentLibrary.COLLECTION &&
        it.collection != com.longrange.dragcurve.exchange.FactoryAmmo.COLLECTION }
    val main = library.filter { it.collection.isEmpty() }
    Group {
        val imported = main.maxOfOrNull { it.updatedAt }?.takeIf { it > 0 }
        NavRow("Bullet library", if (main.isEmpty()) "not imported" else "${main.size} bullets", first = true,
            sub = if (main.isEmpty()) "Optional. Without one you enter the BC from the box" else
                "Imported " + Browser.localDate(imported ?: 0L) + " · tap to browse") {
            AppState.open(ScreenId.BULLET_LIBRARY, "filter" to "1")
        }
        library.filter { it.collection.isNotEmpty() }.groupBy { it.collection }.forEach { (name, list) ->
            NavRow(name, "${list.size}", sub = (list.firstNotNullOfOrNull { it.provenance?.license?.takeIf { l -> l.isNotBlank() } }?.let { "$it · " } ?: "") + "tap to remove") {
                FileFlows.removeCollection(name, list.size)
            }
        }
        NavRow("Import a bullet library…", sub = "A Skyward bullet library file") { FileFlows.importBulletLibrary() }
        NavRow("Download a bullet or drag file…", sub = "A published bullet table or drag file whose web address you type") { FileFlows.askUrl() }
        if (library.isNotEmpty()) NavRow("Export bullet library…", sub = "As a library file or a table (.csv)") { FileFlows.export(LibraryKind.BULLETS, library = true) }
        if (main.isNotEmpty()) NavRow("Remove bullet library") { FileFlows.removeMainLibrary() }
    }
}

@Composable
private fun DatabasesSection() {
    val store = AppState.store
    val list = ProfileBrowser.sources(store).filter { it.id != ProfileBrowser.LINKED_EP_ID }
    Header("Profile databases")
    Note("Firearms and ammo in a database are copied into My gear when you tick them in Browse and tap Import. The databases are only read, never changed. " +
        "A browser can't keep a link to a file, so Skyward keeps a copy of each database file you choose, in this browser.")
    Group {
        EmpiricalLinkRow()
        list.forEach { s ->
            val read = (if (s.receivedAt != 0L) "shared " + ago(s.receivedAt) + " · " else "") +
                if (s.lastReadAt == 0L) "not read yet" else "last read " + ago(s.lastReadAt)
            val sub = if (DataFiles.reachable(s)) "Kept in this browser · $read"
                else "Can't open: the copy kept in this browser is gone. Remove it and add the file again"
            NavRow(s.name, sub = sub) { manageSource(s) }
        }
        InfoRow("Empirical backups in Google Drive", "", sub = "In the Android app. Not available on the web yet")
        NavRow("Add a database…", sub = "An Empirical Precision backup, or a Skyward Ballistics library or backup file") { addDatabase() }
        NavRow("Browse database", sub = "Search the databases and import firearms and ammo") {
            AppState.open(ScreenId.PROFILE_BROWSER, "kind" to "1")
        }
    }
    Note(WEB_EP_HELP)
}

internal fun addDatabase(then: (ProfileSource) -> Unit = {}) = Browser.openFile("") { f ->
    if (f != null) AppState.busy("Reading the file…") {
        try { then(DataFiles.link(f)) } catch (e: Exception) { AppState.alert("Can't add that file", e.message ?: e.toString()) }
    }
}

@Composable
private fun EmpiricalLinkRow() {
    val link = EmpiricalWeb.linked()
    if (link == null) {
        NavRow("Link an Empirical backup file…", first = true,
            sub = "Optional. Skyward keeps a copy and updates those firearms and ammo from it; pick a newer backup to refresh them") { EmpiricalWeb.pickAndLink() }
        return
    }
    val t = EmpiricalWeb.lastRefresh()
    val last = if (t == 0L) "never refreshed" else "refreshed " + Browser.localTime(t)
    val reach = if (DataFiles.fileOf(link)?.isFile != true) "Can't open the copy: link the backup again · " else ""
    NavRow(ProfileBrowser.LINKED_EP_NAME, first = true, sub = reach + EmpiricalWeb.fileName() +
        "\nCopy kept in this browser · $last" + (EmpiricalWeb.lastResult()?.let { " · $it" } ?: "")) { EmpiricalWeb.manage() }
}

private fun manageSource(s: ProfileSource) {
    if (s.id == ProfileBrowser.LINKED_EP_ID) { EmpiricalWeb.manage(); return }
    AppState.choose(s.name, listOf("Rename", "Remove")) { which ->
        if (which == 0) {
            AppState.input("Rename database", "Name", s.name) { name -> ProfileBrowser.rename(AppState.store, s.id, name); AppState.changed() }
        } else {
            AppState.confirm("Remove \"${s.name}\"?", "The copy kept in this browser is deleted; the file you chose it from is not touched, and what you imported from it stays. You can add it again later.",
                "Remove", danger = true) { DataFiles.unlink(s) }
        }
    }
}

private class BackupState { var actionDone = false }

@Composable
fun BackupSyncScreen(route: Route) {
    @Suppress("UNUSED_VARIABLE") val rev = AppState.rev
    val state = RouteState.of(route) { BackupState() }
    var persisted by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) {
        Browser.persisted { persisted = it }
        if (!state.actionDone) {
            state.actionDone = true
            when (route.arg("action")) {
                "export" -> AppState.confirm("Export everything (backup)", "Firearms, ammo, your bullets, the bullet library, target cards and round counts in one file.", "Export…") {
                    FileFlows.export(LibraryKind.MASTER)
                }
                "sync" -> SyncFlow.start()
            }
        }
    }
    val snap = AppState.store.snapshot()
    ScreenFrame(route.id.title, route) {
        Header("How your data is kept safe")
        Note(safetyPoints(persisted))

        SharedSyncSection()

        Header("Automatic backup file")
        Note("Not available on the web yet: a web page can't write files into a folder by itself. Use Export everything (backup), below, now and then.")

        com.longrange.dragcurve.web.DriveSyncSection()

        Header("Coriolis base station")
        Note("Sending gear to a Coriolis base station works from the Android app: a web page can't reach the base station on its Wi-Fi.")

        Header("Earlier copies on this device")
        Group {
            val n = runCatching { WebStores.snapshots.list().size }.getOrDefault(0)
            NavRow("Restore an earlier copy…", "$n", first = true, sub = "One a day, and one before every import, refresh, library removal and sync that deletes something") {
                AppState.open(ScreenId.SNAPSHOTS)
            }
        }

        Header("Export")
        Group {
            NavRow("Export everything (backup)", "all", first = true, sub = "Firearms, ammo, your bullets, the bullet library, target cards and round counts in one file") {
                FileFlows.export(LibraryKind.MASTER)
            }
            NavRow("Export chosen parts…", sub = "Pick firearms, ammo, bullets, library bullets, target cards or round counts") { AppState.open(ScreenId.PARTS) }
            NavRow("Export Firearms", "${snap.rifles.size}") { FileFlows.export(LibraryKind.RIFLES) }
            NavRow("Export Ammo", "${snap.loads.size}", sub = "includes the bullets they use") { FileFlows.export(LibraryKind.LOADS) }
            NavRow("Export My Bullets", "${snap.bullets.size}") { FileFlows.export(LibraryKind.BULLETS) }
        }
        Note("On iPhone the file goes to the share sheet: tap Save to Files to keep it in Files, iCloud Drive or Google Drive. Elsewhere it is downloaded.")

        Header("Import")
        Group {
            NavRow("Import files…", first = true, sub = importSub()) { FileFlows.importFiles() }
        }
        Note("Pick a file and you choose which of its firearms, ammo, bullets, library bullets, target cards and round counts to bring in: that only adds and updates, never deletes, and the most recently edited copy wins. " +
            "The files in a .zip are merged whole. A safety copy is taken first. Published drag files and bullet tables from other sources are kept as their own named libraries, apart from your bullet library.")
        EndSpace()
    }
}

private fun safetyPoints(persisted: Boolean?): String {
    val points = listOf(
        "In this browser: everything is kept in this browser on this device until you clear its website data. Other browsers and devices don't see it.",
        "Safety copies: Skyward keeps the last 10 copies here — one a day, and one before every import, refresh, library removal or sync that deletes something. Restore one below.",
        "Backup file: Export everything (below) puts all your data in one file. Keep it in Files, iCloud Drive or Google Drive, and import it on any device to get everything back.",
        "Optional: a shared sync file, below, keeps your phones, tablets and PCs in step.",
    )
    val warn = when {
        Browser.isIos && !Browser.standalone ->
            "\n\nSafari can clear a website's data when it hasn't been opened for a few weeks. Add Skyward to the Home Screen (Share → Add to Home Screen) and open it from there, and export a backup now and then."
        persisted == false -> "\n\nThis browser may clear the data when the device runs short of space. Export a backup now and then."
        else -> ""
    }
    return points.joinToString("\n") { "•  $it" } + warn
}

@Composable
private fun SharedSyncSection() {
    val st = WebSharedSync.status()
    Header("Sync with a shared file")
    Group {
        if (!st.on) {
            NavRow("Choose or create the shared file…", first = true,
                sub = "For example skyward-sync.json in a Google Drive folder. Every phone, tablet and PC that uses the same file shows the same firearms, ammo, bullets, target cards and round counts after Sync") {
                SyncFlow.chooseFile()
            }
        } else {
            InfoRow("File", st.fileName, first = true)
            val line = when {
                st.lastResult == null -> "Not synced yet"
                !st.lastOk -> st.lastResult
                else -> "Synced " + ago(st.lastSyncAt) + " · " + st.lastResult
            }
            InfoRow("Status", "", sub = line)
            CustomRow {
                BigButton("Sync", Modifier.semantics { contentDescription = "Sync with the shared file" }) { SyncFlow.pickAndSync() }
            }
            WebSharedSync.unsaved?.let { (name, _) ->
                NavRow("Save the updated shared file…", sub = "Not saved yet: save $name over the old one, or the other devices won't see this device's changes") { WebSharedSync.saveMerged() }
            }
            NavRow("Change shared file…") { SyncFlow.chooseFile() }
            NavRow("Stop using this file", sub = "Everything stays on this device and in the file") {
                AppState.confirm("Stop syncing with \"${st.fileName}\"?", "Everything stays on this device, and the file stays where it is. You can choose it again any time.", "Stop") {
                    WebSharedSync.turnOff()
                }
            }
        }
    }
    Note("Sync reads the shared file, adds what is new on either side, applies deletions, keeps the newest change of each record, and writes the result back, so this device and the file end up the same. App settings are not synced.")
    Note("In a browser Skyward can't keep the file open between visits (iPhone Safari doesn't allow it), so a sync here takes two steps: tap Sync and pick the shared file, " +
        "then save the updated file Skyward hands back over the old one — on iPhone: Save to Files, the same folder, the same name, Replace. " +
        "Syncing automatically is only available in the Android and Windows apps.")
}

internal object SyncFlow {
    fun start() {
        val st = WebSharedSync.status()
        if (!st.on) { chooseFile(); return }
        AppState.confirm("Sync with the shared file", "Pick the shared file (${st.fileName}) so this device and the file can be merged.", "Choose the file…") { pickAndSync() }
    }

    fun chooseFile() = show(Dialog.Confirm(
        "Shared sync file",
        "Every device that should show the same firearms, ammo and bullets uses the same file.\n\n" +
            "First device: create the file, then save it, for example as ${SyncFile.FILE_NAME} in a Google Drive folder.\n" +
            "Other devices: choose that same file. In the file picker, tap Browse and Google Drive (or Drive) to find it.",
        yes = "Choose the file…", no = "Cancel", neutral = "Create a new file…", onNeutral = { run(SyncFile.FILE_NAME, null) },
    ) { pickAndSync() })

    fun pickAndSync() = Browser.openFile("") { f ->
        if (f == null) return@openFile
        if (f.bytes.size > LibraryIngest.MAX_BYTES) { AppState.alert("Sync didn't finish", "The shared file is larger than ${LibraryIngest.MAX_BYTES / (1024 * 1024)} MB."); return@openFile }
        run(f.name, LibraryIngest.decode(f.bytes))
    }

    fun run(name: String, text: String?, allowDeletions: Int = 0, allowEmpty: Boolean = false) {
        AppState.busy("Syncing…") {
            val (o, merged) = WebSharedSync.run(name, text, allowDeletions, allowEmpty)
            when (o) {
                is SharedFileSync.Outcome.Done ->
                    if (merged != null) show(Dialog.Confirm("Synced", o.text + "\n\nNow save the updated file over the old one ($name): on iPhone tap Save to Files, open the folder the shared file is in, " +
                        "keep the name and tap Save, then Replace. Until it is saved, the other devices don't see this device's changes.",
                        yes = "Save the shared file…", no = "Later") { WebSharedSync.saveMerged() })
                    else AppState.alert("Synced", o.text + "\n\nThe shared file already holds all of this; there is nothing to save.")
                is SharedFileSync.Outcome.Failed -> AppState.alert("Sync didn't finish", o.text)
                is SharedFileSync.Outcome.NeedsConfirmation -> show(Dialog.Confirm(
                    "Remove ${o.count} record(s) on this device?", o.text + "\n\nA safety copy is taken first (Restore an earlier copy, below).",
                    yes = "Remove and sync", danger = true) { run(name, text, o.count, allowEmpty) })
                is SharedFileSync.Outcome.FileEmptied -> show(Dialog.Confirm(
                    if (o.missing) "The shared file is missing" else "The shared file is empty", o.text,
                    yes = "Write this device's data into it", neutral = "Choose another file…", onNeutral = { chooseFile() }) { run(name, text, allowDeletions, true) })
            }
        }
    }
}

internal fun keepSharedBackup(text: String): ProfileSource =
    SharedIntake.store(AppState.store, DataFiles.root, text, SharedIntake.sharedFile(DataFiles.root).path, com.longrange.dragcurve.web.nowMs()).also { AppState.changed() }
