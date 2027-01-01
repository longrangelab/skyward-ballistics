package com.longrange.dragcurve.web

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.longrange.dragcurve.sync.RemoteFile
import com.longrange.dragcurve.sync.RemoteMeta
import com.longrange.dragcurve.sync.SyncEngine
import com.longrange.dragcurve.sync.SyncFile
import com.longrange.dragcurve.sync.SyncResult
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@JsFun("() => window.skyward.driveClientId()") private external fun jsClientId(): String
@JsFun("() => window.skyward.online()") private external fun jsOnline(): Boolean
@JsFun("(s, h, q) => window.skyward.driveSignIn(s, h, q)") private external fun jsSignIn(state: String, hint: String, silent: Boolean)
@JsFun("() => window.skyward.takeDriveReturn()") private external fun jsTakeReturn(): String
@JsFun("(t) => window.skyward.driveRevoke(t)") private external fun jsRevoke(token: String)
@JsFun("(m, u, t, c, b, cb) => window.skyward.driveFetch(m, u, t, c, b, cb)")
private external fun jsDriveFetch(method: String, url: String, token: String, contentType: String, body: String, cb: (Int, String) -> Unit)

object DriveSync {
    private const val API = "https://www.googleapis.com/drive/v3"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
    private const val FIELDS = "id,name,version,headRevisionId,createdTime,modifiedTime"
    private const val DEBOUNCE_MS = 5_000
    private const val RESUME_GAP_MS = 30_000L
    private const val PERIODIC_MS = 120_000
    private const val RENEW_GAP_MS = 10 * 60_000L

    private val file = File("/data/web/drive.json")

    var enabled by mutableStateOf(false); private set
    var auto by mutableStateOf(true); private set
    var email by mutableStateOf<String?>(null); private set
    var running by mutableStateOf(false); private set
    var lastSyncAt by mutableStateOf(0L); private set
    var lastResult by mutableStateOf<String?>(null); private set
    var lastOk by mutableStateOf(true); private set
    var needsSignIn by mutableStateOf(false); private set

    private var deviceId = ""
    private var token = ""
    private var tokenUntil = 0L
    private var lastAttempt = 0L
    private var lastRenewTry = 0L
    private var pendingState = ""
    private var again = false
    private var debounceSeq = 0

    val configured: Boolean get() = jsClientId().isNotBlank()

    private fun load() {
        val o = runCatching { JSONObject(file.readText()) }.getOrNull() ?: JSONObject()
        enabled = o.optBoolean("enabled", false)
        auto = o.optBoolean("auto", true)
        email = o.optString("email", "").ifEmpty { null }
        lastSyncAt = o.optLong("lastOk", 0L)
        lastResult = o.optString("lastResult", "").ifEmpty { null }
        lastOk = o.optBoolean("lastResultOk", true)
        needsSignIn = o.optBoolean("needsSignIn", false)
        deviceId = o.optString("deviceId", "").ifEmpty { "web-" + java.util.UUID.randomUUID().toString() }
        token = o.optString("token", "")
        tokenUntil = o.optLong("tokenUntil", 0L)
        lastAttempt = o.optLong("lastAttempt", 0L)
        lastRenewTry = o.optLong("lastRenewTry", 0L)
        pendingState = o.optString("pendingState", "")
    }

    private fun save() {
        File("/data/web").mkdirs()
        file.writeText(JSONObject()
            .put("enabled", enabled).put("auto", auto).put("email", email ?: "")
            .put("lastOk", lastSyncAt).put("lastResult", lastResult ?: "").put("lastResultOk", lastOk)
            .put("needsSignIn", needsSignIn).put("deviceId", deviceId)
            .put("token", token).put("tokenUntil", tokenUntil).put("lastAttempt", lastAttempt)
            .put("lastRenewTry", lastRenewTry).put("pendingState", pendingState)
            .toString())
    }

    fun start() {
        load()
        val back = jsTakeReturn()
        if (back.isNotEmpty()) {
            val p = back.split('&').mapNotNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 }?.let { decode(it[0]) to decode(it[1]) } }.toMap()
            val stateOk = pendingState.isNotEmpty() && p["state"] == pendingState
            pendingState = ""
            val t = p["access_token"]
            if (stateOk && !t.isNullOrEmpty()) {
                token = t
                tokenUntil = nowMs() + ((p["expires_in"]?.toLongOrNull() ?: 3600L) - 120L) * 1000L
                if (!enabled) { enabled = true; lastResult = null }
                needsSignIn = false
                save()
                request(manual = true)
            } else {
                if (stateOk && enabled) {
                    needsSignIn = true
                    record(false, "Sign-in needed — tap \"Sign in to Google Drive\"", false)
                } else if (stateOk) {
                    AppState.alert("Couldn't sign in to Google Drive", explain(p["error"] ?: "", p["error_description"] ?: ""))
                }
                save()
            }
        } else if (enabled && auto) {
            onAppResume()
        }
        AppState.addDataListener { onLocalChange() }
        Browser.onVisible { onAppResume() }
        periodic()
    }

    private fun periodic() {
        Browser.later(PERIODIC_MS) {
            if (enabled && auto && hasToken() && jsOnline()) request(manual = false)
            periodic()
        }
    }

    private fun onLocalChange() {
        if (!enabled || !auto || running) return
        val seq = ++debounceSeq
        Browser.later(DEBOUNCE_MS) { if (seq == debounceSeq) request(manual = false) }
    }

    fun onAppResume() {
        if (!enabled || !auto) return
        if (nowMs() - lastAttempt < RESUME_GAP_MS) return
        if (!hasToken()) { renewQuietly(); return }
        request(manual = false)
    }

    fun syncNow() {
        if (!enabled) return
        if (!hasToken()) { signIn(); return }
        request(manual = true)
    }

    fun setAuto(on: Boolean) {
        auto = on
        save()
        if (on) request(manual = false)
    }

    fun turnOff(revoke: Boolean) {
        if (revoke && token.isNotEmpty()) jsRevoke(token)
        enabled = false; email = null; lastResult = null; lastOk = true; lastSyncAt = 0L; needsSignIn = false
        token = ""; tokenUntil = 0L; lastAttempt = 0L
        save()
    }

    fun signIn() {
        if (!configured) { AppState.alert("Google Drive sync isn't set up", NOT_SET_UP); return }
        if (!jsOnline()) { AppState.alert("No connection", "Signing in to Google Drive needs a connection."); return }
        pendingState = java.util.UUID.randomUUID().toString()
        save()
        jsSignIn(pendingState, email ?: "", false)
    }

    private fun hasToken() = token.isNotEmpty() && nowMs() < tokenUntil

    private fun renewQuietly() {
        val now = nowMs()
        if (!jsOnline()) { record(false, "Offline — will sync when online", false); return }
        if (now - lastRenewTry < RENEW_GAP_MS) return
        if (AppState.stack.size > 2 || AppState.top.id.tab == null || AppState.dialogs.isNotEmpty()) {
            record(false, "Waiting to renew the Google sign-in — tap Sync now", false)
            return
        }
        lastRenewTry = now
        pendingState = java.util.UUID.randomUUID().toString()
        save()
        jsSignIn(pendingState, email ?: "", true)
    }

    private fun request(manual: Boolean) {
        if (!enabled) return
        if (!jsOnline()) { record(false, "Offline — will sync when online", false); return }
        if (!hasToken()) {
            if (manual) signIn() else renewQuietly()
            return
        }
        if (running) { again = true; return }
        running = true
        lastAttempt = nowMs()
        save()
        runOnce(attempt = 1) { finished ->
            running = false
            if (finished && again && enabled) { again = false; request(manual = false) }
        }
    }

    private class Copy(val meta: RemoteMeta, val text: String)

    private fun runOnce(attempt: Int, done: (Boolean) -> Unit) {
        listCopies { copies, err ->
            if (copies == null) { fail(err!!); done(false); return@listCopies }
            downloadAll(copies, ArrayList()) { downloaded, err2 ->
                if (downloaded == null) { fail(err2!!); done(false); return@downloadAll }
                val remote = Replay(downloaded)
                val result: SyncResult = SyncEngine(deviceId, maxAttempts = 1).sync(AppState.store, remote, lastSyncAt)
                AppState.changed()
                if (!result.ok) { record(false, "Failed: ${result.error}", false); done(true); return@downloadAll }
                applyWrites(remote, downloaded) { status ->
                    when (status) {
                        WriteStatus.OK -> {
                            if (email == null) fetchEmail()
                            record(true, summary(result, remote), true)
                            done(true)
                        }
                        WriteStatus.CHANGED -> if (attempt < 3) runOnce(attempt + 1, done) else {
                            record(false, "Failed: The sync file kept changing while syncing (another device syncing at the same time). It will be tried again.", false)
                            done(true)
                        }
                        is WriteStatus.Error -> { fail(status.e); done(false) }
                    }
                }
            }
        }
    }

    private fun summary(r: SyncResult, remote: Replay): String {
        val parts = mutableListOf("${r.pulled} pulled", "${if (remote.uploads.isEmpty()) 0 else r.pushed} pushed")
        if (r.conflicts > 0) parts += "${r.conflicts} conflict${if (r.conflicts == 1) "" else "s"} (newest kept)"
        if (r.messages.isNotEmpty()) parts += r.messages.first()
        return parts.joinToString(", ")
    }

    private class Replay(private val copies: List<Copy>) : RemoteFile {
        val uploads = ArrayList<Pair<String?, String>>()
        val deletes = ArrayList<String>()
        override fun list(): List<RemoteMeta> = copies.map { it.meta }
        override fun meta(id: String): RemoteMeta? = copies.firstOrNull { it.meta.id == id }?.meta
        override fun download(id: String): String = copies.first { it.meta.id == id }.text
        override fun create(content: String): RemoteMeta { uploads += null to content; return RemoteMeta("new", "0", "9999") }
        override fun update(id: String, content: String): RemoteMeta { uploads += id to content; return meta(id)!! }
        override fun delete(id: String) { deletes += id }
    }

    private sealed class WriteStatus {
        object OK : WriteStatus()
        object CHANGED : WriteStatus()
        class Error(val e: DriveError) : WriteStatus()
    }

    private fun applyWrites(r: Replay, read: List<Copy>, done: (WriteStatus) -> Unit) {
        val up = r.uploads.lastOrNull()
        fun deletes(i: Int) {
            if (i >= r.deletes.size) { done(WriteStatus.OK); return }
            call("DELETE", "$API/files/${enc(r.deletes[i])}", allow404 = true) { _, e -> if (e != null) done(WriteStatus.Error(e)) else deletes(i + 1) }
        }
        when {
            up == null -> deletes(0)
            up.first == null -> create(up.second) { e ->
                if (e != null) { done(WriteStatus.Error(e)); return@create }
                listCopies { now, _ -> if (now != null && now.size > 1) done(WriteStatus.CHANGED) else deletes(0) }
            }
            else -> {
                val id = up.first!!
                val seen = read.first { it.meta.id == id }.meta.version
                call("GET", "$API/files/${enc(id)}?fields=" + enc("$FIELDS,trashed"), allow404 = true) { res, e ->
                    if (e != null) { done(WriteStatus.Error(e)); return@call }
                    val o = runCatching { JSONObject(res!!.second) }.getOrNull()
                    if (res!!.first == 404 || o == null || o.optBoolean("trashed", false) || versionOf(o) != seen) { done(WriteStatus.CHANGED); return@call }
                    call("PATCH", "$UPLOAD/files/${enc(id)}?uploadType=media&fields=" + enc(FIELDS), body = up.second,
                        contentType = "${SyncFile.MIME}; charset=UTF-8") { _, e2 -> if (e2 != null) done(WriteStatus.Error(e2)) else deletes(0) }
                }
            }
        }
    }

    private fun create(content: String, done: (DriveError?) -> Unit) {
        val boundary = "skyward-" + java.util.UUID.randomUUID().toString()
        val metadata = JSONObject().put("name", SyncFile.FILE_NAME).put("mimeType", SyncFile.MIME).put("parents", JSONArray().put("appDataFolder"))
        val body = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata.toString()).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: ").append(SyncFile.MIME).append("; charset=UTF-8\r\n\r\n")
            append(content).append("\r\n")
            append("--").append(boundary).append("--\r\n")
        }
        call("POST", "$UPLOAD/files?uploadType=multipart&fields=" + enc(FIELDS), body = body,
            contentType = "multipart/related; boundary=$boundary") { _, e -> done(e) }
    }

    private fun listCopies(done: (List<RemoteMeta>?, DriveError?) -> Unit) {
        val out = ArrayList<RemoteMeta>()
        fun page(token: String?) {
            val url = "$API/files?spaces=appDataFolder" +
                "&q=" + enc("name = '${SyncFile.FILE_NAME}' and trashed = false") +
                "&fields=" + enc("nextPageToken,files($FIELDS)") + "&orderBy=" + enc("createdTime") + "&pageSize=100" +
                (token?.let { "&pageToken=" + enc(it) } ?: "")
            call("GET", url) { res, e ->
                if (e != null) { done(null, e); return@call }
                val o = runCatching { JSONObject(res!!.second) }.getOrNull() ?: run { done(null, DriveError.Other("Google Drive sent an unreadable answer.")); return@call }
                val files = o.optJSONArray("files")
                if (files != null) for (i in 0 until files.length()) out += metaOf(files.getJSONObject(i))
                val next = o.optString("nextPageToken", "").ifEmpty { null }
                if (next != null) page(next) else done(out, null)
            }
        }
        page(null)
    }

    private fun downloadAll(metas: List<RemoteMeta>, acc: ArrayList<Copy>, done: (List<Copy>?, DriveError?) -> Unit) {
        if (acc.size == metas.size) { done(acc, null); return }
        val m = metas[acc.size]
        call("GET", "$API/files/${enc(m.id)}?alt=media") { res, e ->
            if (e != null) { done(null, e); return@call }
            acc += Copy(m, res!!.second)
            downloadAll(metas, acc, done)
        }
    }

    private fun fetchEmail() {
        call("GET", "$API/about?fields=" + enc("user(emailAddress)")) { res, e ->
            if (e != null || res == null) return@call
            runCatching { JSONObject(res.second).optJSONObject("user")?.optString("emailAddress", "")?.ifEmpty { null } }.getOrNull()?.let { email = it; save() }
        }
    }

    private sealed class DriveError(val text: String) {
        class Auth(text: String) : DriveError(text)
        class Offline : DriveError("Offline")
        class Http(val code: Int, text: String) : DriveError(text)
        class Other(text: String) : DriveError(text)
    }

    private fun call(method: String, url: String, body: String = "", contentType: String = "", allow404: Boolean = false,
                     done: (Pair<Int, String>?, DriveError?) -> Unit) {
        jsDriveFetch(method, url, token, contentType, body) { code, text ->
            when {
                code == -1 -> done(null, DriveError.Offline())
                code in 200..299 || (allow404 && code == 404) -> done(code to text, null)
                else -> {
                    val (reason, message) = runCatching {
                        val e = JSONObject(text).getJSONObject("error")
                        val r = e.optJSONArray("errors")?.optJSONObject(0)?.optString("reason", "") ?: ""
                        r.ifEmpty { e.optString("status", "") } to e.optString("message", "")
                    }.getOrDefault("" to "")
                    if (code == 401 || (code == 403 && (reason.contains("insufficient", true) || reason.contains("SCOPE", true) || message.contains("insufficient", true))))
                        done(null, DriveError.Auth("Google Drive refused the sign-in ($code${if (message.isNotEmpty()) ": $message" else ""})."))
                    else done(null, DriveError.Http(code, "Google Drive error $code${if (message.isNotEmpty()) ": $message" else ""}"))
                }
            }
        }
    }

    private fun fail(e: DriveError) {
        when (e) {
            is DriveError.Auth -> {
                token = ""; tokenUntil = 0L; needsSignIn = true
                record(false, "Sign-in needed — ${e.text}", false)
            }
            is DriveError.Offline -> record(false, "Offline — will sync when online", false)
            is DriveError.Http -> if (e.code >= 500 || e.code == 429) record(false, "Offline — will sync when online", false)
                else record(false, "Failed: ${e.text}", false)
            is DriveError.Other -> record(false, "Failed: ${e.text}", false)
        }
    }

    private fun record(ok: Boolean, text: String, success: Boolean) {
        if (!enabled) return
        lastResult = text
        lastOk = ok
        if (success) { lastSyncAt = nowMs(); needsSignIn = false }
        save()
    }

    private fun metaOf(o: JSONObject): RemoteMeta = RemoteMeta(o.optString("id", ""), versionOf(o), o.optString("createdTime", ""))
    private fun versionOf(o: JSONObject): String =
        o.optString("version", "").ifEmpty { o.optString("headRevisionId", "") }.ifEmpty { o.optString("modifiedTime", "") }

    private fun enc(s: String): String {
        val sb = StringBuilder()
        for (b in s.encodeToByteArray()) {
            val c = (b.toInt() and 0xff)
            if (c.toChar().isLetterOrDigit() && c < 128 || c.toChar() in "-_.~") sb.append(c.toChar())
            else sb.append('%').append(c.toString(16).uppercase().padStart(2, '0'))
        }
        return sb.toString()
    }

    private fun decode(s: String): String {
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val hex = if (c == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
            if (hex != null) { out.write(hex); i += 3 }
            else { val b = (if (c == '+') " " else c.toString()).encodeToByteArray(); out.write(b, 0, b.size); i++ }
        }
        return out.toByteArray().decodeToString()
    }

    private fun explain(error: String, description: String): String = when (error) {
        "access_denied" -> "Access wasn't given. To sync, sign in again and allow Skyward to use its own hidden folder in your Google Drive."
        "interaction_required", "login_required", "consent_required" -> "Google needs you to sign in again. Tap \"Sign in to Google Drive\"."
        "redirect_uri_mismatch", "invalid_client", "unauthorized_client" ->
            "Google didn't accept this web address for Skyward. The Web client in the Google Cloud project needs this site's address (see the setup notes)."
        else -> "Google sign-in failed: ${description.ifEmpty { error.ifEmpty { "unknown error" } }}"
    }

    const val NOT_SET_UP = "Google Drive sync needs a one-time setup of this web app with Google (a Web sign-in client in the " +
        "same Google Cloud project as the Android app). Until then, move data with a backup file or the shared sync file."
}
