package com.longrange.dragcurve.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

@Composable
fun DriveSyncSection() {
    Header("Google Drive sync")
    Group {
        if (!DriveSync.enabled) {
            NavRow("Sign in to Google Drive", first = true, sub = "Keep firearms, ammo, bullets and target cards in step across your devices",
                enabled = DriveSync.configured) { DriveSync.signIn() }
        } else {
            InfoRow("Account", DriveSync.email ?: "Google account", first = true)
            var tick by remember { mutableStateOf(0) }
            LaunchedEffect(Unit) { while (true) { delay(30_000); tick++ } }
            tick
            val line = when {
                DriveSync.running -> "Syncing…"
                DriveSync.lastResult == null -> "Not synced yet"
                !DriveSync.lastOk -> DriveSync.lastResult!!
                else -> "Synced " + ago(DriveSync.lastSyncAt) + " · " + DriveSync.lastResult
            }
            InfoRow("Status", "", sub = line)
            if (DriveSync.needsSignIn) NavRow("Sign in to Google Drive", sub = "Google needs you to confirm access again") { DriveSync.signIn() }
            NavRow("Sync now") { DriveSync.syncNow() }
            SwitchRow("Automatic sync", DriveSync.auto, { DriveSync.setAuto(it) },
                sub = "On start, when you come back to the app, and a few seconds after changes")
            NavRow("Turn off sync") {
                AppState.show(Dialog.Confirm(
                    "Turn off Google Drive sync?",
                    "Everything stays on this phone, and the copy in your Google Drive stays too. You can turn sync on again any time.",
                    yes = "Turn off", neutral = "Turn off and remove access", onNeutral = { DriveSync.turnOff(revoke = true) },
                    onYes = { DriveSync.turnOff(revoke = false) },
                ))
            }
        }
    }
    Note(
        if (!DriveSync.configured) DriveSync.NOT_SET_UP
        else "Your data is stored in your own Google Drive, in a hidden app folder (it doesn't show in your Drive file list, and nothing goes " +
            "to any other server). It is the same folder the Android app uses, so the phone, this browser and the PC stay in step. " +
            "Changes are merged record by record: the newest edit wins and deletions carry over. App settings are not synced. " +
            "On the web, Google gives access for an hour at a time; Skyward renews it by itself when you open the app, or when you tap Sync now."
    )
}

fun ago(t: Long): String {
    if (t == 0L) return "never"
    val s = (nowMs() - t) / 1000
    return when {
        s < 60 -> "just now"
        s < 3600 -> (s / 60).let { "$it minute${if (it == 1L) "" else "s"} ago" }
        s < 86_400 -> (s / 3600).let { "$it hour${if (it == 1L) "" else "s"} ago" }
        else -> (s / 86_400).let { "$it day${if (it == 1L) "" else "s"} ago" }
    }
}
