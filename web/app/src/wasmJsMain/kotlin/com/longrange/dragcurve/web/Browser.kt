package com.longrange.dragcurve.web

@JsFun("(cb) => window.skyward.loadAll(cb)") private external fun jsLoadAll(cb: (String) -> Unit)
@JsFun("(p, d, t) => window.skyward.put(p, d, t)") private external fun jsPut(path: String, b64: String, t: Double)
@JsFun("(p) => window.skyward.remove(p)") private external fun jsRemove(path: String)
@JsFun("() => window.skyward.storageError()") private external fun jsStorageError(): String
@JsFun("(cb) => window.skyward.persisted(cb)") private external fun jsPersisted(cb: (Int) -> Unit)
@JsFun("() => window.skyward.standalone()") private external fun jsStandalone(): Boolean
@JsFun("() => window.skyward.isIos()") private external fun jsIsIos(): Boolean
@JsFun("(a, cb) => window.skyward.openFile(a, cb)") private external fun jsOpenFile(accept: String, cb: (String, String) -> Unit)
@JsFun("(n, m, d, cb) => window.skyward.saveFile(n, m, d, cb)") private external fun jsSaveFile(name: String, mime: String, b64: String, cb: (String) -> Unit)
@JsFun("(t, x, cb) => window.skyward.shareText(t, x, cb)") private external fun jsShareText(title: String, text: String, cb: (String) -> Unit)
@JsFun("(x, cb) => window.skyward.copyText(x, cb)") private external fun jsCopyText(text: String, cb: (Int) -> Unit)
@JsFun("(u) => window.skyward.openLink(u)") private external fun jsOpenLink(url: String)
@JsFun("(u, cb) => window.skyward.fetchBytes(u, cb)") private external fun jsFetchBytes(url: String, cb: (Int, String, String, String) -> Unit)
@JsFun("(cb) => window.skyward.locate(cb)") private external fun jsLocate(cb: (Double, Double, Double, Double) -> Unit)
@JsFun("(cb) => window.skyward.orientationPermission(cb)") private external fun jsOrientationPermission(cb: (Int) -> Unit)
@JsFun("(cb) => window.skyward.startOrientation(cb)") private external fun jsStartOrientation(cb: (Double, Double, Double, Double) -> Unit)
@JsFun("() => window.skyward.stopOrientation()") private external fun jsStopOrientation()
@JsFun("(cb) => window.skyward.onBack(cb)") private external fun jsOnBack(cb: () -> Unit)
@JsFun("() => window.skyward.push()") private external fun jsPush()
@JsFun("() => window.skyward.back()") private external fun jsBack()
@JsFun("(n) => history.go(n)") private external fun jsGo(n: Int)
@JsFun("() => window.skyward.bootDone()") private external fun jsBootDone()
@JsFun("(t) => window.skyward.bootError(t)") private external fun jsBootError(text: String)
@JsFun("() => window.skyward.prefersDark()") private external fun jsPrefersDark(): Boolean
@JsFun("() => window.skyward.prefersReducedMotion()") private external fun jsPrefersReducedMotion(): Boolean
@JsFun("(ms, cb) => window.skyward.timeout(ms, cb)") private external fun jsTimeout(ms: Int, cb: () -> Unit)
@JsFun("(ms) => window.skyward.localTime(ms)") private external fun jsLocalTime(ms: Double): String
@JsFun("(ms) => window.skyward.localDate(ms)") private external fun jsLocalDate(ms: Double): String
@JsFun("(ms) => window.skyward.tzOffsetMin(ms)") private external fun jsTzOffsetMin(ms: Double): Int
@JsFun("(cb) => window.skyward.onVisible(cb)") private external fun jsOnVisible(cb: () -> Unit)

class PickedFile(val name: String, val bytes: ByteArray) {
    val text: String get() = bytes.decodeToString().removePrefix("﻿")
}

class Fix(val lat: Double, val lon: Double, val altitudeM: Double?, val accuracyM: Double)

object Browser {
    fun loadAll(cb: (String) -> Unit) = jsLoadAll(cb)
    fun put(path: String, bytes: ByteArray, t: Long) = jsPut(path, java.util.Base64.getEncoder().encodeToString(bytes), t.toDouble())
    fun remove(path: String) = jsRemove(path)
    fun storageError(): String = jsStorageError()
    fun persisted(cb: (Boolean?) -> Unit) = jsPersisted { cb(if (it < 0) null else it == 1) }
    val standalone: Boolean get() = jsStandalone()
    val isIos: Boolean get() = jsIsIos()

    fun openFile(accept: String = "", cb: (PickedFile?) -> Unit) = jsOpenFile(accept) { name, b64 ->
        cb(if (name.isEmpty()) null else PickedFile(name, java.util.Base64.getDecoder().decode(b64)))
    }

    fun saveFile(name: String, bytes: ByteArray, mime: String = "application/json", cb: (String) -> Unit = {}) =
        jsSaveFile(name, mime, java.util.Base64.getEncoder().encodeToString(bytes), cb)

    fun saveText(name: String, text: String, mime: String = "application/json", cb: (String) -> Unit = {}) = saveFile(name, text.encodeToByteArray(), mime, cb)
    fun shareText(title: String, text: String, cb: (String) -> Unit = {}) = jsShareText(title, text, cb)
    fun copyText(text: String, cb: (Boolean) -> Unit = {}) = jsCopyText(text) { cb(it == 1) }
    fun openLink(url: String) = jsOpenLink(url)

    fun fetch(url: String, cb: (ByteArray?, String, String) -> Unit) = jsFetchBytes(url) { status, b64, etag, lm ->
        when {
            status == -1 -> cb(null, "Couldn't reach that address. Check the connection; some servers don't allow downloads from web pages.", "")
            status != 200 -> cb(null, "The server answered $status for that address.", "")
            else -> cb(java.util.Base64.getDecoder().decode(b64), etag, lm)
        }
    }

    fun locate(cb: (Fix?, String) -> Unit) = jsLocate { lat, lon, alt, acc ->
        if (acc >= 0 && !lat.isNaN()) cb(Fix(lat, lon, alt.takeUnless { it.isNaN() }, acc), "")
        else cb(null, when (acc) {
            -1.0 -> "Location access is off for this site. On iPhone: Settings, Privacy & Security, Location Services, Safari Websites (or Skyward), While Using."
            -3.0 -> "No position was found in time. Try outdoors, or type it in."
            else -> "No position is available. Turn on Location Services, or type it in."
        })
    }

    fun orientationPermission(cb: (Boolean) -> Unit) = jsOrientationPermission { cb(it == 1) }

    fun startOrientation(cb: (Double?, Double, Double, Double?) -> Unit) = jsStartOrientation { h, b, g, a ->
        cb(h.takeUnless { it.isNaN() }, b, g, a.takeUnless { it.isNaN() })
    }
    fun stopOrientation() = jsStopOrientation()

    fun onBack(cb: () -> Unit) = jsOnBack(cb)
    fun pushHistory() = jsPush()
    fun historyBack() = jsBack()
    fun historyGo(n: Int) = jsGo(n)
    fun bootDone() = jsBootDone()
    fun bootError(text: String) = jsBootError(text)
    val prefersDark: Boolean get() = jsPrefersDark()
    val prefersReducedMotion: Boolean get() = jsPrefersReducedMotion()
    fun later(ms: Int, cb: () -> Unit) = jsTimeout(ms, cb)
    fun onVisible(cb: () -> Unit) = jsOnVisible(cb)

    fun localTime(ms: Long): String = jsLocalTime(ms.toDouble())
    fun localDate(ms: Long): String = jsLocalDate(ms.toDouble())
    fun tzOffsetMinutes(ms: Long): Int = jsTzOffsetMin(ms.toDouble())
}
