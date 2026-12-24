/*
 * Skyward Ballistics web app: works offline at the range. On the first visit every file of the
 * app is saved on this phone; after that the app opens from the phone, with or without signal.
 * A new version is saved in the background and used from the next start. Only the app's own
 * files are cached; the app sends nothing anywhere.
 *
 * VERSION and FILES are filled in by the build (web/app/build.gradle.kts, task webSite).
 */
const VERSION = "2136f254b284";
const FILES = ["./", "658820f72b4617efb380.wasm", "689af2accb4b6f59339f.wasm", "drive-config.js", "icons/apple-touch-icon.png", "icons/icon-192.png", "icons/icon-512.png", "icons/icon-maskable-512.png", "icons/logo.png", "index.html", "manifest.webmanifest", "platform.js", "skyward.js"];
const CACHE = "skyward-" + VERSION;

self.addEventListener("install", (e) => {
    e.waitUntil(caches.open(CACHE).then((c) => c.addAll(FILES)));
});

self.addEventListener("activate", (e) => {
    e.waitUntil((async () => {
        for (const k of await caches.keys()) if (k.startsWith("skyward-") && k !== CACHE) await caches.delete(k);
        await self.clients.claim();
    })());
});

self.addEventListener("fetch", (e) => {
    const req = e.request;
    if (req.method !== "GET" || new URL(req.url).origin !== self.location.origin) return;
    e.respondWith((async () => {
        const cache = await caches.open(CACHE);
        const hit = await cache.match(req, { ignoreSearch: true });
        if (hit) return hit;
        try {
            const res = await fetch(req);
            if (res && res.ok) cache.put(req, res.clone());
            return res;
        } catch (err) {
            if (req.mode === "navigate") { const home = await cache.match("index.html"); if (home) return home; }
            throw err;
        }
    })());
});
