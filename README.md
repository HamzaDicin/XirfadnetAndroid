# XirfadNet for Android

Native Android app for [XirfadNet](https://xirfadnet.com), the construction jobs platform of Djibouti.
It uses the **same live Supabase backend** as the website, with the same rules (RLS, SQL functions,
the `phone-account` Edge Function). The app never changes the backend.

- Kotlin, Jetpack Compose, Material 3, one activity, type-safe Navigation Compose
- MVVM with data / domain / UI layers, Hilt, coroutines + `StateFlow`, an `AppResult` type for every data call
- supabase-kt (auth, postgrest, storage, realtime, functions) on Ktor + OkHttp
- French (default), English and Arabic (full right-to-left); texts are generated from the website's translation files
- minSdk 24, compile / target SDK 37, R8 on release builds

The work is split in phases; [`docs/FEATURE_PARITY.md`](docs/FEATURE_PARITY.md) lists every web feature,
the phase that brings it to the app, and what is already done.

## Setup

Requirements: JDK 21, Android SDK with platform 37.2 (Android Studio installs it), or only the command-line tools.

1. Clone the repository.
2. Create `local.properties` in the project root (it is git-ignored, never commit it):

   ```properties
   sdk.dir=/path/to/Android/sdk
   SUPABASE_URL=https://qzmplrbmgfkrbwsrasji.supabase.co
   SUPABASE_ANON_KEY=<the anon / publishable key from Supabase → Project Settings → API>
   # Optional: base URL used in shared links and e-mail redirects (default https://xirfadnet.com)
   SITE_URL=https://xirfadnet.com
   ```

   Only the public **anon** key goes in the app. The service-role key must never be in the app, in this
   repository or in CI. A build without these two values still installs and shows a "not configured" screen.

3. Build and install a debug version on a connected phone or emulator:

   ```bash
   ./gradlew installDebug            # or: ./gradlew assembleDebug → app/build/outputs/apk/debug/app-debug.apk
   ```

   The debug app has its own id (`com.xirfadnet.app.debug`), so it installs next to the release app.

### Checks

```bash
./gradlew lintDebug detekt testDebugUnitTest
```

Unit tests include Robolectric Compose UI tests, so no emulator is needed.

### Release build and signing

The release build is minified with R8 and signed with your upload key. Give the key through
environment variables or `local.properties`:

```properties
RELEASE_STORE_FILE=/absolute/path/to/upload-key.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=...
RELEASE_KEY_PASSWORD=...
VERSION_NAME=1.0.0
VERSION_CODE=1
```

```bash
./gradlew assembleRelease bundleRelease   # APK in app/build/outputs/apk/release, AAB in app/build/outputs/bundle/release
```

To create a key once: `keytool -genkeypair -v -keystore upload-key.jks -keyalg RSA -keysize 4096 -validity 10000 -alias upload`.
Keep the file and its passwords outside the repository.

## Continuous integration

| Workflow | When | What |
|---|---|---|
| `.github/workflows/ci.yml` | every pull request and push to `main` | lint, detekt, unit tests, debug APK (uploaded as an artifact) |
| `.github/workflows/release.yml` | a tag `v*` (for example `v1.0.0`) | tests, signed APK + AAB; the APK is attached to a GitHub Release, the AAB is a workflow artifact |

Repository secrets to add (Settings → Secrets and variables → Actions):

| Secret | Value |
|---|---|
| `SUPABASE_URL` | project URL |
| `SUPABASE_ANON_KEY` | anon / publishable key |
| `RELEASE_KEYSTORE_BASE64` | `base64 -w0 upload-key.jks` |
| `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` | the key's passwords and alias |

## Translations

The website's `fr.json`, `en.json` and `ar.json` are copied into `i18n/web/`
(`scripts/sync-web-i18n.sh /path/to/web-repo`). Texts that only the app needs are in `i18n/app/`.
The Gradle task `generateI18n` turns them into Android string and plural resources and a `Txt` object with
typed functions for texts that take values (for example `Txt.notif_applicationNew(job = …, worker = …)`).
The build fails when a key or a placeholder is missing in one of the three languages.
Do not edit the generated files; edit the JSON files.

Database names are shown in the current language (`name_fr`, `name_en`, `name_ar`), with French then English as fallback.

## Architecture

```
            ┌──────────────────────── UI (Compose) ─────────────────────────┐
            │ screens  ←  ViewModels (StateFlow<UiState>)  ←  navigation    │
            └───────────────────────────────┬───────────────────────────────┘
                                            │ AppResult<T> / Flow
            ┌───────────────────────── domain / core ───────────────────────┐
            │ PhoneAccount · Validators · ErrorMapper · formatters · UiText │
            └───────────────────────────────┬───────────────────────────────┘
                                            │
            ┌──────────────────────────── data ─────────────────────────────┐
            │ repositories (AuthRepository, …)   DataStore   Room (later)   │
            │ supabase-kt: Auth · Postgrest · Storage · Realtime · Functions │
            └───────────────────────────────┬───────────────────────────────┘
                                            │ HTTPS (anon key + user JWT, RLS)
                                Supabase project (shared with the website)
```

Packages under `com.xirfadnet.app`: `core` (pure Kotlin rules shared with the web: phone accounts,
validation, error mapping, languages), `data` (Supabase, preferences, repositories),
`ui` (theme, components, navigation, one package per feature).

Security rules the app follows:

- Only the anon key; every read and write goes through Row Level Security. Permission errors are shown
  as a message, never worked around.
- Phone and WhatsApp numbers are never requested or shown for signed-out users.
- The admin area is shown only when the database function `is_admin()` returns true; the app never
  grants or changes admin rights.
- Phone accounts sign in through an internal login address; the app only ever shows the phone number.

## Web and app differences

Where the website's code and the original brief disagreed, the app follows the website's code and SQL.

1. Somali is not in the app; the `*_so` columns are left as they are.
2. Theme: light, dark **and "same as system"** (the website has light and dark only).
3. Public lists use infinite scroll instead of numbered pages (same order and page size). Admin lists keep the website's numbered pages (20 per page).
4. Worker sign-up is by phone number only, employer sign-up by e-mail, as on the website (the website has no e-mail option for workers).
5. Password reset by e-mail works for e-mail accounts only; phone accounts are reset by an administrator, as on the website.
6. Tenders (phase 5): the posted view, the management screen and "My tenders" work as on the website. Management links are kept on the phone (newest first, at most 20) instead of in the browser, so a link saved on the website does not appear in the app until it is opened once in the app. The management screen refreshes every minute while it is on screen. A worker's name on a quote opens their profile.
7. Account deletion (phase 7; the website has none, Google Play requires one): Account → "Request account deletion" sends a message to the administrators' contact inbox (`contact_messages`), after a confirmation. The message holds the user id, the login and the role; an administrator deletes the account from the admin area. No backend change. Administrators do not see this section. Phone accounts send their phone number; the admin inbox never shows their internal login address.
8. Employer sign-up: the optional company registration document is picked with the system file picker (image or PDF). It is sent right after sign-up when a session comes back, as on the website. If e-mail confirmation is on, it is sent later from the Verification page. A failed upload does not block the new account.
9. Bottom bar: workers and employers get Home · Jobs · Workers · Messages · Dashboard (Messages shows the unread count). Signed-out users and admins get Tenders instead of Messages. Admins get Home · Jobs · Workers · Tenders · Admin; the Admin tab replaces Messages and Dashboard. The notification bell is in the top bar for every signed-in user.
10. Messages and notifications (phase 4): chat history loads 50 messages at a time and pages back on scroll (the website loads the last 500). The notification list pages through every notification (the website shows the last 100), and the bell opens the full list instead of a dropdown. Its count comes from the server, not from the loaded rows. Realtime runs only while the app is on screen.
11. Admin (phase 6): the sign-up and activity charts use Vico; "by trade" and "by location" are drawn as native horizontal bars. Verification documents open in the app (images, and PDFs through the system PDF renderer, up to 10 pages), with "open in another app" through a 2-minute signed link. CSV exports are written to the app cache and shared through the Android share sheet. Trades and locations are edited in French, English and Arabic only; a new row copies the French name into the Somali column so the website still shows a name. Reordering is done by editing the sort order, as on the website.

12. Deep links (phase 7): the app opens these website links itself — `/jobs/<id>`, `/workers/<id>`, `/tenders/<id>`, `/tenders/new`, `/tenders/manage/<token>` and `/reset-password`. Every other address of the website keeps opening in the browser. A malformed id shows the "Page not found" screen. "Log in" from a job, worker or tender page comes back to that page after logging in (the website's `?next=`); only paths of this site are accepted as `next`.
13. Job, worker and tender pages have a Share button that sends the public website link through the Android share sheet.
14. Offline: besides trades, locations and site settings, the app keeps the last copy of "My jobs", "My applications" and the conversation list, and shows it when the network is down (with the offline banner). These copies belong to the signed-in user, are removed at sign-out and are not included in Android backups. Home and My tenders can be refreshed by pulling down, like the other lists.

More differences are listed in `docs/FEATURE_PARITY.md` §6.

## App Links (opening website links in the app)

The links above open in the app without asking only when Android can verify that the app and the website belong
together. The website must serve [`docs/assetlinks.json`](docs/assetlinks.json) at
`https://xirfadnet.com/.well-known/assetlinks.json` (content type `application/json`, no redirect), with the
`REPLACE_…` values filled in:

| Value | Where to find it |
|---|---|
| Play App Signing key SHA-256 | Play Console → the app → Test and release → App integrity → App signing |
| Upload key SHA-256 | `keytool -list -v -keystore upload-key.jks -alias upload` (line `SHA256:`) |
| Debug key SHA-256 (optional, for testing debug builds) | `keytool -list -v -keystore ~/.android/debug.keystore -storepass android` — it differs on every computer |

Until the file is online, Android shows the usual "open with" choice, or the browser opens the link; the app still
works. To check on a phone: `adb shell pm get-app-links com.xirfadnet.app` (`verified` next to `xirfadnet.com`).
To test one link: `adb shell am start -a android.intent.action.VIEW -d "https://xirfadnet.com/jobs/<id>"`.
The host follows `SITE_URL`; the app never changes the website.

## Fonts and assets

The logos are the official artwork, unchanged. IBM Plex Sans Arabic (SIL Open Font License, see
`third_party/`) is used for Arabic; Latin languages use the system font.
