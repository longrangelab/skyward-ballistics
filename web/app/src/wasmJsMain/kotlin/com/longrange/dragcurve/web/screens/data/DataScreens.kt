package com.longrange.dragcurve.web.screens.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.longrange.dragcurve.exchange.LibraryIngest
import com.longrange.dragcurve.exchange.SharedIntake
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.BigButton
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.EndSpace
import com.longrange.dragcurve.web.Group
import com.longrange.dragcurve.web.Header
import com.longrange.dragcurve.web.Intake
import com.longrange.dragcurve.web.NavRow
import com.longrange.dragcurve.web.Note
import com.longrange.dragcurve.web.PickedFile
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.ScreenFrame
import com.longrange.dragcurve.web.ScreenId

private class OpenState {
    var started = false
    var text by mutableStateOf("Reading the file…")
    var finished by mutableStateOf(false)
}

@Composable
fun OpenFileScreen(route: Route) {
    val st = RouteState.of(route) { OpenState() }
    LaunchedEffect(Unit) {
        if (st.started) return@LaunchedEffect
        st.started = true
        val f = Intake.file
        Intake.file = null
        if (f == null) { st.text = "Nothing was opened: no file came with it."; st.finished = true } else receive(st, f)
    }
    ScreenFrame("Skyward Ballistics", route) {
        Note(st.text)
        if (st.finished) {
            BigButton("Choose a file…") { Browser.openFile("") { f -> if (f != null) { st.finished = false; st.text = "Reading the file…"; receive(st, f) } } }
            Note("Skyward reads an Empirical Precision backup, a Skyward Ballistics library or backup file, a bullet table (.csv), a drag file (.drg) or a .zip of those.")
        }
        EndSpace()
    }
}

private fun receive(st: OpenState, f: PickedFile) {
    AppState.busy("Reading the file…") {
        if (f.bytes.size > SharedIntake.MAX_BYTES) {
            refuse(st, "That file is larger than ${SharedIntake.MAX_BYTES / (1024 * 1024)} MB, which is more than a backup or library should be."); return@busy
        }
        when (val got = SharedIntake.sniff(f.bytes, f.name)) {
            is SharedIntake.Received.EmpiricalBackup -> {
                val src = try { keepSharedBackup(got.text) } catch (e: Exception) {
                    refuse(st, "The backup could not be kept (${e.message ?: e::class.simpleName})."); return@busy
                }
                st.text = "The backup is kept as \"${src.name}\"."
                st.finished = true
                AppState.back()
                DataFiles.openShared(src.id)
            }
            is SharedIntake.Received.Library -> confirmImport(st, got.prepared)
            is SharedIntake.Received.Refused -> refuse(st, got.message)
        }
    }
}

private fun confirmImport(st: OpenState, p: LibraryIngest.Prepared) {
    val what = p.formatNames.singleOrNull() ?: "${p.items.size} files"
    st.text = "Import $what?"
    AppState.show(Dialog.Confirm("Import $what?", "${p.rifles} firearms, ${p.loads} ammo, ${p.bullets} bullets." +
        (if (p.skipped.isNotEmpty()) "\n\n${p.skipped.size} file(s) could not be read and will be left out." else ""),
        yes = "Import", onNo = { st.text = "Nothing was imported."; st.finished = true; AppState.back() }) {
        AppState.busy("Importing…") {
            try {
                val rep = LibraryIngest.commit(AppState.store, p)
                AppState.changed()
                done(st, "Import finished", ReportText.long(rep))
            } catch (e: Exception) {
                AppState.changed()
                done(st, "Import failed", e.message ?: e.toString())
            }
        }
    })
}

private fun refuse(st: OpenState, message: String) = done(st, "Can't use that file", message)

private fun done(st: OpenState, title: String, message: String) {
    st.text = title
    st.finished = true
    AppState.show(Dialog.Alert(title, message) { AppState.back() })
}

@Composable
fun ImportFromAppScreen(route: Route) {
    ScreenFrame(route.id.title, route) {
        Header("Import profiles from another calculator app")
        Note("The Skyward Ballistics app for Android can copy your firearm and ammo profiles from a ballistic calculator app on the same phone. " +
            "It only reads: nothing is saved, changed or deleted in the other app, and nothing is added to Skyward until you have reviewed what was read and tapped Import.")
        Note("This needs Android: a web page can't read another app's screens, so it isn't available here. Profiles that the Android app imported reach this device " +
            "through a backup file or the shared sync file.")

        Header("Import from a file instead")
        Group {
            NavRow("Import files…", first = true, sub = "A Skyward Ballistics library or backup file, a bullet table (.csv), a drag file (.drg) or a .zip of them") {
                FileFlows.importFiles()
            }
            NavRow("Add a database…", sub = "An Empirical Precision backup, or a Skyward Ballistics library or backup file, to browse and import by tick") {
                addDatabase { AppState.open(ScreenId.PROFILE_BROWSER, "kind" to "1") }
            }
            NavRow("Import / export", sub = "Every import, export and library option") { AppState.open(ScreenId.LIBRARIES) }
        }
        Note(WEB_EP_HELP)
        EndSpace()
    }
}
