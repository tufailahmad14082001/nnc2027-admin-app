# NNC 2027 Admin — Android app

A real Android app for the National Nurses Convention 2027 admin panel
and gate scanner. It is a **WebView app**: the admin website runs inside
the app, installed on the phone like a normal app.

## What it does

The app has two tabs at the bottom:

| Tab | What it opens |
| --- | --- |
| **Admin** | https://nnc2027-test.pages.dev/demo/admin.html (the test admin panel) |
| **Gate Scanner** | https://nnc2027-test.pages.dev/demo/scan.html (the gate QR scan page) |

So the app always shows the live test website — when the website is
updated (new design, new features), the app shows the new version
automatically. There is no separate copy of the website inside the app.

The app handles what the website needs:
- JavaScript is on (the admin panel needs it).
- Camera permission for the QR scanner (the phone asks once, when the
  scanner is first used).
- File upload (for the statement PDF on the admin page).
- The phone back button goes back inside the app first.
- If the site cannot be reached (no internet), a Retry screen is shown.

## Security — please read

- **No keys, passwords or secrets are in this app.** Nothing to steal.
- Login happens inside the website itself: the admin key (or gate key)
  is typed into the website's own login form, exactly as on the website.
- Every check (login, approve/reject, gate scan) is done by the **server**.
  The app does not add security by itself — it only makes the website
  easier to reach. If someone gets the app file, they still cannot log
  in without the key, and they cannot approve anyone without it.
- The app does not save the key. You type it once into the website's
  login; how long you stay logged in is decided by the website's own
  session (7 days).

## How the APK is built (GitHub Actions)

1. Push this project to a GitHub repo (see below).
2. GitHub Actions builds the APK automatically on every push to `main`.
3. Download the APK from **Actions** (the `nnc2027-admin-debug-apk`
   artifact) — or, for a version tag such as `v1.0`, from **Releases**.
4. No signing key is needed: the debug APK is signed with the standard
   debug key and installs on a phone like a normal app.

## How to install it on a phone

1. Download the `.apk` file onto the phone (from Actions or Releases).
2. Open the file. If the phone asks, allow **"Install unknown apps"**
   for the browser / file app you used, then install.
3. Open **NNC 2027 Admin**. Tap **Admin** or **Gate Scanner** at the
   bottom, then type the key on the website's login screen.

## What Esum needs to do (the one step only he can do)

Create a GitHub repo for this app on his phone (the GitHub App used
here cannot create repos), then push this project into it:

1. On github.com, create a new public repo named `nnc2027-admin-app`.
2. Upload / push all the files in this folder into it.
3. Wait for the green tick on **Actions** — the APK is ready to download.

## Switching to the live site later

The app currently loads the **test** site (`nnc2027-test.pages.dev`).
To point it at the live site instead, change the two web addresses at
the top of `app/src/main/java/pk/nsm/nnc2027/admin/MainActivity.kt`
(`ADMIN_URL` and `SCAN_URL`), then push — a new APK is built.

## Project facts

- App name: **NNC 2027 Admin**
- Package: `pk.nsm.nnc2027.admin`
- App icon: the NSM logo (navy background)
- Minimum Android: 8.0 (API 24). Works on all modern phones.
- Language: Kotlin. Build: Gradle 8.7, Android Gradle Plugin 8.5.2.
