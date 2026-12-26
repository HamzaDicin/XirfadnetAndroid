# XirfadNet for Android

Native Android app for [XirfadNet](https://xirfadnet.com), the construction jobs platform of Djibouti.
It uses the **same live Supabase backend** as the website, with the same rules (RLS, SQL functions,
the `phone-account` Edge Function). The app never changes the backend.

- The look of the website's current version ("Redesign v3"): the same colours, font, icons, photos and page order, in light and dark
- Made for slow connections: a page opens with what was shown last and is refreshed behind it ([how](#slow-connections))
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
            │ repositories (AuthRepository, …) · DataStore · Room (copies)  │
            │ supabase-kt: Auth · Postgrest · Storage · Realtime · Functions │
            └───────────────────────────────┬───────────────────────────────┘
                                            │ HTTPS (anon key + user JWT, RLS)
                                Supabase project (shared with the website)
```

Packages under `com.xirfadnet.app`: `core` (rules shared with the web: phone accounts, validation, error mapping,
languages; and how pages load, `core/load`), `data` (Supabase, preferences, copies on the phone, repositories),
`ui` (theme, components, navigation, one package per feature).

Security rules the app follows:

- Only the anon key; every read and write goes through Row Level Security. Permission errors are shown
  as a message, never worked around.
- Phone and WhatsApp numbers are never requested or shown for signed-out users.
- The admin area is shown only when the database function `is_admin()` returns true; the app never
  grants or changes admin rights.
- Phone accounts sign in through an internal login address; the app only ever shows the phone number.

### Slow connections

Every page gets its data from a `Loader` (one thing) or a `PagedLoader` (a list with a filter), both in `core/load`:

- **First what is there.** A page shows the row it was opened from or the copy kept on the phone, and asks the server
  behind it. The parts of a page load on their own: a slow or failed one does not hold back the others and has its own "Retry".
- **When it asks again.** When the page is opened and the data is older than 30 seconds (as on the website), when something was
  changed in the app (`Changes`), and when the network comes back after a failure. A failed refresh leaves what is shown.
- **What the user does shows at once** and is taken back if the server refuses. One tap is one request, and `ViewModel.finish { }`
  lets an action end, and be reported, although the page was left.
- **Nothing typed is lost.** Forms and filters survive Android closing the app; messages wait in the `Outbox` until the server has them.
- **One HTTP client** (`NetworkModule`, `SupabaseModule`): 20 s to connect, 30 s of silence and 60 s for an answer, reads are tried
  up to three times, and at most four pictures load at the same time so that the texts come first.
- **One place for the session.** `SessionKeeper` restores and renews it; requests wait for a valid token instead of failing.
  The profile and the admin rights (`Account`) are asked for again when the user comes back to the app, as on the website.

## Web and app differences

Where the website's code and the original brief disagreed, the app follows the website's code and SQL.

1. Somali is not in the app; the `*_so` columns are left as they are.
2. Theme: light, dark **and "same as system"** (the website has light and dark only).
3. Long lists load more as you scroll instead of numbered pages (same order; 12 rows at a time, 20 in the admin area).
4. Worker sign-up is by phone number only, employer sign-up by e-mail, as on the website (the website has no e-mail option for workers).
5. Password reset by e-mail works for e-mail accounts only; phone accounts are reset by an administrator, as on the website.
6. Tenders (phase 5): the posted view, the management screen and "My tenders" work as on the website. Management links are kept on the phone (newest first, at most 20) instead of in the browser, so a link saved on the website does not appear in the app until it is opened once in the app. People without an account find them on the tenders page (the website lists them only in "My tenders", which needs an account). The management screen asks for new quotes every minute while it is on screen. A worker's name on a quote opens their profile.
7. Account deletion (phase 7; the website has none, Google Play requires one): Account → "Request account deletion" sends a message to the administrators' contact inbox (`contact_messages`), after a confirmation. The message holds the user id, the login and the role; an administrator deletes the account from the admin area. No backend change. Administrators do not see this section. Phone accounts send their phone number; the admin inbox never shows their internal login address.
8. Employer sign-up: the optional company registration document is picked with the system file picker (image or PDF). It is sent right after sign-up when a session comes back, as on the website. If e-mail confirmation is on, it is sent later from the Verification page. A failed upload does not block the new account.
9. The header (logo, language, light / dark, bell, account menu) and the bottom bar are the website's: Home · Jobs · Workers · Tenders, then Messages (with a dot when something is unread) and Dashboard for workers and employers, Admin for admins, Log in for visitors. Before the redesign signed-in users had five entries, without Tenders. The bell opens the list of notifications as a page instead of a dropdown. A conversation has no bottom bar, so that there is room to write. Short messages appear over the header as on the website, green for what was done and red for what was refused; in dark mode their colours are dark too.
10. Messages and notifications (phase 4): chat history loads 50 messages at a time and pages back on scroll (the website loads the last 500). A message that could not be sent stays in the conversation as "Not sent" and is sent again by itself when the network is back; it can also be sent again or deleted by hand. The notification list pages through every notification (the website shows the last 100). Its count comes from the server, not from the loaded rows. Realtime runs only while the app is on screen.
11. Admin (phase 6): the charts are drawn with Compose, without a chart library; a tap shows the numbers, and in Arabic they run from right to left. Verification documents open in the app (images, and PDFs through the system PDF renderer, up to 10 pages), with "open in another app" through a 2-minute signed link. Nothing of a document stays on the phone. CSV exports are written to the app cache and shared through the Android share sheet. Trades and locations are edited in French, English and Arabic only; a new row copies the French name into the Somali column so the website still shows a name. Reordering is done by editing the sort order, as on the website. Deleting a contact message asks first.
12. Deep links (phase 7): the app opens these website links itself — `/jobs/<id>`, `/workers/<id>`, `/tenders/<id>`, `/tenders/new`, `/tenders/manage/<token>` and `/reset-password`. Every other address of the website keeps opening in the browser. A malformed id shows the "Page not found" screen. "Log in" from a job, worker or tender page comes back to that page after logging in (the website's `?next=`); only paths of this site are accepted as `next`.
13. Job, worker and tender pages have a Share button that sends the public website link through the Android share sheet.
14. Offline: the app keeps the last copy of trades, locations, site settings, the home page and the beginning of the public lists, and of everything that belongs to the signed-in user (profile, documents, jobs, applicants, applications, saved workers, conversations, notifications, tenders and quotes; for admins the lists of the admin area). A page shows its copy at once, and goes on showing it when the network is down (with the offline banner). A user's copies are removed at sign-out and are not included in Android backups. Every list can be refreshed by pulling down.
15. Deleting a photo of the profile or a verification document asks first (the website deletes at once).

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

## Look, fonts and pictures

The colours are the website's CSS variables (`src/index.css`) in `ui/theme/Color.kt`, for light and dark. As on the website,
navy is for normal buttons and links; **orange is only for the one main action of a page**.

- **Font:** `XirfadNet Sans` in `res/font` is Libre Franklin (French, English) and IBM Plex Sans Arabic (Arabic), the website's
  two families, merged into one file per weight. Both are under the SIL Open Font License (`third_party/`).
- **Icons:** the website's [Lucide](https://lucide.dev) icons (ISC licence, `third_party/`) are drawn from their paths in
  `ui/theme/Lucide.kt`. To add one, copy the `d` values of its SVG into a new line there; `mirror = true` turns it round in Arabic.
- **Logos:** the official artwork, unchanged.
- **Photos:** the website's, in `res/drawable-nodpi`, free for commercial use without credit under the
  [Pexels licence](https://www.pexels.com/license/): `photo_hero` [30661413](https://www.pexels.com/photo/30661413/),
  `photo_trust` [10682438](https://www.pexels.com/photo/10682438/), `photo_cta` [41195797](https://www.pexels.com/photo/41195797/),
  `photo_about` [41338369](https://www.pexels.com/photo/41338369/). The people shown are not users of the platform.
