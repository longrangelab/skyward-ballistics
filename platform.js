/*
 * Skyward Ballistics web app: the browser services the Kotlin app calls (web/Browser.kt).
 * Everything stays on this device: files live in this browser's IndexedDB, nothing is sent anywhere.
 */
(function () {
    "use strict";
    var DB_NAME = "skyward", STORE = "files", db = null;

    function openDb() {
        return new Promise(function (resolve, reject) {
            if (db) { resolve(db); return; }
            var req = indexedDB.open(DB_NAME, 1);
            req.onupgradeneeded = function () { req.result.createObjectStore(STORE); };
            req.onsuccess = function () { db = req.result; resolve(db); };
            req.onerror = function () { reject(req.error); };
        });
    }

    // writes are queued and run in order, so a later write of a file always wins
    var queue = Promise.resolve();
    function enqueue(fn) { queue = queue.then(fn).catch(function (e) { console.error("storage", e); window.skyward._storageError = String(e); }); return queue; }

    function b64ToBytes(b64) {
        var bin = atob(b64), out = new Uint8Array(bin.length);
        for (var i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
        return out;
    }
    function bytesToB64(bytes) {
        var s = "", chunk = 0x8000;
        for (var i = 0; i < bytes.length; i += chunk) s += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
        return btoa(s);
    }

    // The drawing is sized for the screen's pixel density at start; if that changes (page zoom), start again.
    (function watchDensity() {
        if (!window.matchMedia) return;
        var mq = window.matchMedia("(resolution: " + window.devicePixelRatio + "dppx)");
        var onChange = function () { if (window.skyward && window.skyward._started) location.reload(); else watchDensity(); };
        if (mq.addEventListener) mq.addEventListener("change", onChange, { once: true });
    })();

    var sk = window.skyward = {
        _storageError: "",

        /** All stored files as JSON [{p, d (base64), t}], to cb. */
        loadAll: function (cb) {
            openDb().then(function (d) {
                var tx = d.transaction(STORE, "readonly"), st = tx.objectStore(STORE), out = [];
                var cur = st.openCursor();
                cur.onsuccess = function () {
                    var c = cur.result;
                    if (c) { out.push({ p: c.key, d: bytesToB64(new Uint8Array(c.value.d)), t: c.value.t }); c.continue(); }
                    else cb(JSON.stringify(out));
                };
                cur.onerror = function () { cb("ERROR:" + cur.error); };
            }).catch(function (e) { cb("ERROR:" + e); });
            if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(function () {});
        },
        put: function (path, b64, t) {
            var bytes = b64ToBytes(b64);
            enqueue(function () {
                return openDb().then(function (d) {
                    return new Promise(function (res, rej) {
                        var tx = d.transaction(STORE, "readwrite");
                        tx.objectStore(STORE).put({ d: bytes.buffer, t: t }, path);
                        tx.oncomplete = res; tx.onerror = function () { rej(tx.error); };
                    });
                });
            });
        },
        remove: function (path) {
            enqueue(function () {
                return openDb().then(function (d) {
                    return new Promise(function (res, rej) {
                        var tx = d.transaction(STORE, "readwrite");
                        tx.objectStore(STORE).delete(path);
                        tx.oncomplete = res; tx.onerror = function () { rej(tx.error); };
                    });
                });
            });
        },
        storageError: function () { return sk._storageError; },
        persisted: function (cb) {
            if (navigator.storage && navigator.storage.persisted) navigator.storage.persisted().then(function (p) { cb(p ? 1 : 0); }).catch(function () { cb(-1); });
            else cb(-1);
        },
        standalone: function () { return (window.matchMedia && window.matchMedia("(display-mode: standalone)").matches) || window.navigator.standalone === true; },
        isIos: function () { return /iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1); },

        /** Lets the user pick a file; cb(name, base64) or cb("", "") when cancelled. */
        openFile: function (accept, cb) {
            var input = document.createElement("input");
            input.type = "file";
            if (accept) input.accept = accept;
            input.style.display = "none";
            var done = false;
            input.onchange = function () {
                done = true;
                var f = input.files && input.files[0];
                if (!f) { cb("", ""); return; }
                var r = new FileReader();
                r.onload = function () { cb(f.name, bytesToB64(new Uint8Array(r.result))); };
                r.onerror = function () { cb("", ""); };
                r.readAsArrayBuffer(f);
                input.remove();
            };
            input.oncancel = function () { if (!done) cb("", ""); input.remove(); };
            document.body.appendChild(input);
            input.click();
        },

        /**
         * Hands a file to the user: the share sheet where there is one (iPhone: Save to Files,
         * AirDrop, Mail, Drive…), otherwise a download. cb("shared" | "downloaded" | "cancelled" | "error:…").
         */
        saveFile: function (name, mime, b64, cb) {
            var blob = new Blob([b64ToBytes(b64)], { type: mime || "application/octet-stream" });
            var file = null;
            try { file = new File([blob], name, { type: blob.type }); } catch (e) {}
            if (file && navigator.canShare && navigator.canShare({ files: [file] }) && sk.isIos()) {
                navigator.share({ files: [file], title: name }).then(function () { cb("shared"); })
                    .catch(function (e) { cb(e && e.name === "AbortError" ? "cancelled" : "error:" + e); });
                return;
            }
            var url = URL.createObjectURL(blob), a = document.createElement("a");
            a.href = url; a.download = name; a.style.display = "none";
            document.body.appendChild(a); a.click();
            setTimeout(function () { URL.revokeObjectURL(url); a.remove(); }, 4000);
            cb("downloaded");
        },
        shareText: function (title, text, cb) {
            if (navigator.share) navigator.share({ title: title, text: text }).then(function () { cb("shared"); })
                .catch(function (e) { cb(e && e.name === "AbortError" ? "cancelled" : "error:" + e); });
            else if (navigator.clipboard) navigator.clipboard.writeText(text).then(function () { cb("copied"); }).catch(function (e) { cb("error:" + e); });
            else cb("error:no share");
        },
        copyText: function (text, cb) {
            if (navigator.clipboard) navigator.clipboard.writeText(text).then(function () { cb(1); }).catch(function () { cb(0); });
            else cb(0);
        },
        openLink: function (url) { window.open(url, "_blank", "noopener"); },

        /** Downloads [url] (https); cb(status, base64, etag, lastModified). */
        fetchBytes: function (url, cb) {
            fetch(url, { cache: "no-store", credentials: "omit", redirect: "follow" }).then(function (r) {
                if (!r.ok) { cb(r.status, "", "", ""); return; }
                return r.arrayBuffer().then(function (buf) {
                    cb(r.status, bytesToB64(new Uint8Array(buf)), r.headers.get("ETag") || "", r.headers.get("Last-Modified") || "");
                });
            }).catch(function (e) { cb(-1, String(e), "", ""); });
        },

        /** One location fix: cb(lat, lon, altitudeM or NaN, accuracyM) or cb(NaN, NaN, NaN, -1 / -2 / -3 for denied / unavailable / timeout). */
        locate: function (cb) {
            if (!navigator.geolocation) { cb(NaN, NaN, NaN, -2); return; }
            navigator.geolocation.getCurrentPosition(function (p) {
                var alt = p.coords.altitude; cb(p.coords.latitude, p.coords.longitude, alt == null ? NaN : alt, p.coords.accuracy);
            }, function (e) { cb(NaN, NaN, NaN, e.code === 1 ? -1 : e.code === 3 ? -3 : -2); },
            { enableHighAccuracy: true, timeout: 30000, maximumAge: 600000 });
        },

        /*
         * Phone orientation for the compass, the angle meter and the cant: cb(headingDeg or NaN, betaDeg, gammaDeg, accuracyDeg or NaN).
         * iPhone asks permission first, and only after a tap; ask(cb2) does that and cb2(1 | 0).
         */
        orientationPermission: function (cb2) {
            var need = typeof DeviceOrientationEvent !== "undefined" && typeof DeviceOrientationEvent.requestPermission === "function";
            if (!need) { cb2(typeof DeviceOrientationEvent !== "undefined" ? 1 : 0); return; }
            DeviceOrientationEvent.requestPermission().then(function (r) { cb2(r === "granted" ? 1 : 0); }).catch(function () { cb2(0); });
        },
        _orient: null,
        startOrientation: function (cb) {
            sk.stopOrientation();
            var absolute = "ondeviceorientationabsolute" in window;
            var handler = function (e) {
                var heading = NaN, acc = NaN;
                if (typeof e.webkitCompassHeading === "number" && e.webkitCompassHeading >= 0) {
                    heading = e.webkitCompassHeading;          // iPhone: degrees from magnetic north, already for the top edge
                    acc = typeof e.webkitCompassAccuracy === "number" ? e.webkitCompassAccuracy : NaN;
                } else if (e.absolute && typeof e.alpha === "number") {
                    heading = (360 - e.alpha) % 360;           // Android Chrome (absolute): alpha counter-clockwise from north
                }
                cb(heading, typeof e.beta === "number" ? e.beta : NaN, typeof e.gamma === "number" ? e.gamma : NaN, acc);
            };
            var type = absolute ? "deviceorientationabsolute" : "deviceorientation";
            window.addEventListener(type, handler);
            sk._orient = { type: type, handler: handler };
        },
        stopOrientation: function () {
            if (sk._orient) { window.removeEventListener(sk._orient.type, sk._orient.handler); sk._orient = null; }
        },

        /** Browser back button: cb() on each Back; push() adds a history entry for a screen opened on top. */
        onBack: function (cb) { window.addEventListener("popstate", function () { cb(); }); },
        push: function () { history.pushState({ skyward: Date.now() }, ""); },
        back: function () { history.back(); },
        bootDone: function () { sk._started = true; var b = document.getElementById("boot"); if (b) { b.classList.add("gone"); setTimeout(function () { b.remove(); }, 400); } },
        bootError: function (text) { var t = document.getElementById("bootText"); if (t) t.textContent = text; },
        prefersDark: function () { return window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches; },
        prefersReducedMotion: function () { return window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches; },
        now: function () { return Date.now(); },
        tzOffsetMin: function (ms) { return -new Date(ms).getTimezoneOffset(); },
        timeout: function (ms, cb) { return setTimeout(cb, ms); },
        localTime: function (ms) { return new Date(ms).toLocaleString(undefined, { day: "numeric", month: "short", year: "numeric", hour: "numeric", minute: "2-digit" }); },
        localDate: function (ms) { return new Date(ms).toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" }); },
        safeTop: function () { var e = document.getElementById("safe"); return e ? parseFloat(getComputedStyle(e).paddingTop) || 0 : 0; },
        safeBottom: function () { var e = document.getElementById("safe"); return e ? parseFloat(getComputedStyle(e).paddingBottom) || 0 : 0; },

        // ------------------------------------------------------------------ Google Drive (sync)
        // Sign-in is a full-page trip to Google and back (OAuth implicit flow), which works in
        // Safari and in an app on the iPhone Home Screen alike. Google hands back a token for one
        // hour in the address; takeDriveReturn() reads it and clears the address.
        driveClientId: function () { return window.SKYWARD_DRIVE_CLIENT_ID || ""; },
        online: function () { return navigator.onLine !== false; },
        driveSignIn: function (state, hint, silent) {
            var redirect = location.origin + location.pathname.replace(/index\.html$/, "");
            var q = {
                client_id: window.SKYWARD_DRIVE_CLIENT_ID, redirect_uri: redirect, response_type: "token",
                scope: "https://www.googleapis.com/auth/drive.appdata", include_granted_scopes: "true", state: state
            };
            if (hint) q.login_hint = hint;
            if (silent) q.prompt = "none"; else if (!hint) q.prompt = "select_account";
            var parts = [];
            for (var k in q) parts.push(encodeURIComponent(k) + "=" + encodeURIComponent(q[k]));
            location.assign("https://accounts.google.com/o/oauth2/v2/auth?" + parts.join("&"));
        },
        /** What Google sent back in the address ("" when nothing), as a query string; the address is cleaned. */
        takeDriveReturn: function () {
            var h = location.hash || "";
            if (h.indexOf("access_token=") < 0 && h.indexOf("error=") < 0) return "";
            history.replaceState(history.state, "", location.pathname + location.search);
            return h.substring(1);
        },
        driveRevoke: function (token) {
            if (!token) return;
            fetch("https://oauth2.googleapis.com/revoke?token=" + encodeURIComponent(token), { method: "POST", credentials: "omit" }).catch(function () {});
        },
        /** One Drive REST call: cb(status, bodyText); status -1 = no connection. */
        driveFetch: function (method, url, token, contentType, body, cb) {
            var headers = { "Authorization": "Bearer " + token, "Accept": "application/json" };
            if (contentType) headers["Content-Type"] = contentType;
            var init = { method: method, headers: headers, credentials: "omit", cache: "no-store" };
            if (body !== null && body !== undefined && body !== "") init.body = body;
            fetch(url, init).then(function (r) { return r.text().then(function (t) { cb(r.status, t); }); })
                .catch(function (e) { cb(-1, String(e)); });
        },
        onVisible: function (cb) { document.addEventListener("visibilitychange", function () { if (!document.hidden) cb(); }); },
    };
})();
