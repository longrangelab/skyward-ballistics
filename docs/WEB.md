# Skyward Ballistics on the web (iPhone and any browser)

The web version is the same calculator as the Android app, in a browser. It is built from the
same engine and data code, so it computes the same numbers and reads and writes the same files.
It is made for iPhone users: open it in Safari and add it to the Home Screen, and it behaves like
an app, including offline at the range.

## Using it on an iPhone

1. Open the web app's address in **Safari**.
2. Tap **Share**, then **Add to Home Screen**. Open Skyward from the Home Screen from then on.
3. Needs iOS 18.2 or newer (the app uses WebAssembly features Safari added in 18.2).

Your data stays in that browser on that phone. Nothing is sent anywhere: the page is a set of
files, and everything you enter is kept in the browser's own storage (IndexedDB). Safari can clear
storage for websites you have not used for a few weeks; an app added to the Home Screen is kept.
Export a backup now and then (More → Backup & sync → Export everything).

## What it does, and what only the Android app does

Everything the phone's calculator, My gear, Analysis and More screens do, the web app does: the
calculator and full solution with truing and target cards, firearms, ammo and bullets with every
editor, the bullet library (imported by you, never built in), round count and barrel cleaning,
hit chance and TNF compare, settings, help, safety copies, and every import and export format.

Only in the Android app, because a web page can't do them:
- reading profiles from another calculator app's screen (this uses Android's accessibility
  service);
- sending gear to the Coriolis base station (Safari blocks a secure page from talking to the
  base's plain Wi-Fi page; export the gear file and load it through the base's own page instead);
- Android's backup to your Google account and the automatic backup folder.

Google Drive sync works as on the phone: the same hidden folder in your Drive, the same merge,
on start, when you come back to the app, a few seconds after a change, and with "Sync now".
Google gives a web page access for an hour at a time, so the app renews it with a quick trip to
Google and back when you open it (no question asked once access was given). The shared sync file
works too: pick the shared file, Skyward merges it, then you save the merged file back over the
old one (Safari can't keep a file open between visits the way Android can).

## Building it

The web app is a separate Gradle build in `web/` (newer Kotlin and Compose than the Android build,
so it never affects the phone or Windows builds). Run it with the root wrapper; `web/build.sh` runs
one build at a time:

    web/build.sh :core:wasmJsNodeTest              the Android unit tests, run on the web engine
    web/build.sh :app:wasmJsBrowserDistribution    the site, in web/app/build/dist/wasmJs/productionExecutable

- `web/core` compiles the Android app's shared packages (engine, model, store, exchange,
  analysis, sync) straight from `app/src/main/java`, unchanged. Browsers have no Java library,
  so `web/core/src/wasmJsMain/kotlin/java/**` and `org/json` hold small stand-ins with the same
  behaviour (files live in an in-memory file system written through to IndexedDB; number
  formatting follows Java exactly). Each shared package also gets a `WebShims.kt` for the
  java.lang pieces Kotlin imports implicitly on the JVM (Math, System, @Synchronized, Charsets,
  String.format).
- The Android unit tests for that code run unchanged on Node (JUnit is mapped onto kotlin.test).
  Tests that need the developer's private test data are counted as skipped.
- `web/app` is the user interface (Compose for Web): one screen for each phone screen, built on
  the same form building blocks as the phone (`Form.kt`), with the platform services (storage,
  files, share sheet, location, compass and tilt) in `resources/platform.js`.

The site needs no server code: any static web host works. It is published with GitHub Pages.
