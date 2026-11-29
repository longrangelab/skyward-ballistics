/*
 * Google Drive sync for the web app: the OAuth client ID of the "Web application" client in the
 * same Google Cloud project as the Android app (so both see the same hidden Drive folder).
 * A client ID is not a secret: it only names the project on Google's sign-in page.
 * Empty = Drive sync shows as not set up. See docs/GOOGLE_CLOUD_SETUP.md, "Web client".
 */
window.SKYWARD_DRIVE_CLIENT_ID = "";
