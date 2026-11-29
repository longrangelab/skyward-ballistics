package com.longrange.dragcurve.web

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document

@JsFun("() => window.skyward.safeTop()") private external fun jsSafeTop(): Double
@JsFun("() => window.skyward.safeBottom()") private external fun jsSafeBottom(): Double

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    WebStores.load { error ->
        if (error != null) { Browser.bootError(error); return@load }
        try {
            AppState.start()
            DriveSync.start()
        } catch (e: Throwable) {
            Browser.bootError("The saved data couldn't be opened: ${e.message}")
            return@load
        }
        SafeArea.top = jsSafeTop().dp
        SafeArea.bottom = jsSafeBottom().dp
        ComposeViewport(document.getElementById("root")!!) { App() }
        Browser.later(150) { Browser.bootDone() }
    }
}
