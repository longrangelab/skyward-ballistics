package com.longrange.dragcurve.web

import androidx.compose.runtime.Composable
import com.longrange.dragcurve.web.screens.analysis.AnalysisScreen
import com.longrange.dragcurve.web.screens.analysis.GuideScreen
import com.longrange.dragcurve.web.screens.analysis.HelpScreen
import com.longrange.dragcurve.web.screens.analysis.HitSimScreen
import com.longrange.dragcurve.web.screens.analysis.MoreScreen
import com.longrange.dragcurve.web.screens.analysis.SettingsScreen
import com.longrange.dragcurve.web.screens.analysis.SnapshotsScreen
import com.longrange.dragcurve.web.screens.analysis.TnfCompareScreen
import com.longrange.dragcurve.web.screens.calc.CalculatorScreen
import com.longrange.dragcurve.web.screens.calc.SolutionScreen
import com.longrange.dragcurve.web.screens.data.BackupSyncScreen
import com.longrange.dragcurve.web.screens.data.ImportFromAppScreen
import com.longrange.dragcurve.web.screens.data.LibrariesScreen
import com.longrange.dragcurve.web.screens.data.OpenFileScreen
import com.longrange.dragcurve.web.screens.data.PartsScreen
import com.longrange.dragcurve.web.screens.data.ProfileBrowserScreen
import com.longrange.dragcurve.web.screens.gear.BarrelCleaningScreen
import com.longrange.dragcurve.web.screens.gear.BulletEditScreen
import com.longrange.dragcurve.web.screens.gear.BulletLibraryScreen
import com.longrange.dragcurve.web.screens.gear.GearScreen
import com.longrange.dragcurve.web.screens.gear.LoadEditScreen
import com.longrange.dragcurve.web.screens.gear.LoadsScreen
import com.longrange.dragcurve.web.screens.gear.RifleEditScreen
import com.longrange.dragcurve.web.screens.gear.RiflesScreen
import com.longrange.dragcurve.web.screens.gear.ShotCounterScreen

enum class ScreenId(val title: String, val tab: Tab? = null) {
    CALCULATOR("Calculator", Tab.CALCULATOR),
    SOLUTION("Full solution"),
    GEAR("My gear", Tab.GEAR),
    RIFLES("Firearms"),
    LOADS("Ammo"),
    BULLET_LIBRARY("Bullets"),
    RIFLE_EDIT("Firearm"),
    LOAD_EDIT("Ammo"),
    BULLET_EDIT("Bullet"),
    SHOT_COUNTER("Round count"),
    BARREL_CLEANING("Barrel cleaning"),
    ANALYSIS("Analysis", Tab.ANALYSIS),
    HIT_SIM("Hit chance"),
    TNF_COMPARE("Compare ammo in the wind"),
    MORE("More", Tab.MORE),
    HELP("Help"),
    GUIDE("Getting started"),
    SNAPSHOTS("Earlier copies"),
    SETTINGS("Settings"),
    LIBRARIES("Import / export"),
    BACKUP_SYNC("Backup & sync"),
    PARTS("Choose what to import"),
    PROFILE_BROWSER("Profiles"),
    OPEN_FILE("Open a file"),
    IMPORT_FROM_APP("Import from another app"),
}

@Composable
fun ScreenContent(route: Route) {
    when (route.id) {
        ScreenId.CALCULATOR -> CalculatorScreen(route)
        ScreenId.SOLUTION -> SolutionScreen(route)
        ScreenId.GEAR -> GearScreen(route)
        ScreenId.RIFLES -> RiflesScreen(route)
        ScreenId.LOADS -> LoadsScreen(route)
        ScreenId.BULLET_LIBRARY -> BulletLibraryScreen(route)
        ScreenId.RIFLE_EDIT -> RifleEditScreen(route)
        ScreenId.LOAD_EDIT -> LoadEditScreen(route)
        ScreenId.BULLET_EDIT -> BulletEditScreen(route)
        ScreenId.SHOT_COUNTER -> ShotCounterScreen(route)
        ScreenId.BARREL_CLEANING -> BarrelCleaningScreen(route)
        ScreenId.ANALYSIS -> AnalysisScreen(route)
        ScreenId.HIT_SIM -> HitSimScreen(route)
        ScreenId.TNF_COMPARE -> TnfCompareScreen(route)
        ScreenId.MORE -> MoreScreen(route)
        ScreenId.HELP -> HelpScreen(route)
        ScreenId.GUIDE -> GuideScreen(route)
        ScreenId.SNAPSHOTS -> SnapshotsScreen(route)
        ScreenId.SETTINGS -> SettingsScreen(route)
        ScreenId.LIBRARIES -> LibrariesScreen(route)
        ScreenId.BACKUP_SYNC -> BackupSyncScreen(route)
        ScreenId.PARTS -> PartsScreen(route)
        ScreenId.PROFILE_BROWSER -> ProfileBrowserScreen(route)
        ScreenId.OPEN_FILE -> OpenFileScreen(route)
        ScreenId.IMPORT_FROM_APP -> ImportFromAppScreen(route)
    }
}
