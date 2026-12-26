# XirfadNet — Web ↔ Android feature parity

Source of truth: `ThegreatHamza/XirfadNet` @ `97eb10f` (React + Vite) and its six SQL migrations.
The live Supabase project (`qzmplrbmgfkrbwsrasji`) was checked read-only on 2026-12-09: it has exactly these six
migrations applied (`init_schema` … `phone_accounts`), the 19 public tables listed below with RLS on, and the
`phone-account` Edge Function deployed (v1, `verify_jwt = false`). **No backend change is needed for any item in
this document** except the ones marked 🔒 in §7, which wait for your written approval.

**Redesign (2026-12-25).** The look, the texts and the order of the pages now follow the website's "Redesign v3" (`23b5299`).
Between `97eb10f` and that commit the website's database, functions and rules did not change, and the redesign of the app
needed no backend change either. Notes in *italics* about a phase describe the state at the end of that phase.

Legend: `[ ]` to do · `[x]` built and covered by unit / UI tests (each phase's "what to test" list is the on-device check) · **P1…P7** = phase that delivers it · 🔒 = needs your approval.

---

## 1. Screen map (every web route → Android destination)

| Web route | Web file | Android screen (type-safe route) | Who | Phase |
|---|---|---|---|---|
| `/` | `public/Home.tsx` | `HomeScreen` (`Home`) | all | P2 |
| `/jobs` | `public/Jobs.tsx` | `JobsScreen` (`Jobs(trade?, location?, pay?, q?)`) | all | P2 |
| `/jobs/:id` | `public/JobDetail.tsx` | `JobDetailScreen` (`JobDetail(id)`) | all | P2 / P3 |
| `/workers` | `public/Workers.tsx` | `WorkersScreen` (`Workers(...)`) | all | P2 |
| `/workers/:id` | `public/WorkerDetail.tsx` | `WorkerDetailScreen` (`WorkerDetail(id)`) | all | P2 / P3 |
| `/tenders` | `public/Tenders.tsx` | `TendersScreen` | all | P5 |
| `/tenders/new` | `public/TenderNew.tsx` | `TenderNewScreen` (form, then the posted view) | all (no account) | P5 |
| `/tenders/:id` | `public/TenderDetail.tsx` | `TenderDetailScreen` | all | P5 |
| `/tenders/manage/:token` | `public/TenderManage.tsx` | `TenderManageScreen(token)` | anyone with the token | P5 |
| `/dashboard/tenders` | `dashboard/MyTenders.tsx` | `MyTendersScreen` | worker, employer | P5 |
| `/about` | `public/About.tsx` | `AboutScreen` | all | P2 |
| `/contact` | `public/Contact.tsx` | `ContactScreen` | all | P2 |
| `/terms`, `/privacy` | `public/Legal.tsx` | `LegalScreen(kind)` | all | P2 |
| `*` | `public/NotFound.tsx` | `NotFoundScreen` (bad deep link) | all | P7 |
| `/login` | `auth/Login.tsx` | `LoginScreen(next?)` | signed out | P1 |
| `/signup` | `auth/Signup.tsx` | `SignupPage` (`Signup(role?)`), with the "check your e-mail" view | signed out | P1 |
| `/forgot-password` | `auth/ForgotPassword.tsx` | `ForgotPasswordPage` | signed out | P1 |
| `/reset-password` | `auth/ResetPassword.tsx` | `ResetPasswordPage` (App Link) | recovery session | P1 / P7 |
| `/dashboard` | `dashboard/Dashboard.tsx` | `DashboardScreen` (`WorkerDashboard` / `EmployerDashboard`) | worker / employer | P3 |
| `/dashboard/profile` | `dashboard/ProfileEdit.tsx` | `ProfileEditScreen` | worker, employer | P2 |
| `/dashboard/verification` | `dashboard/Verification.tsx` | `VerificationScreen` | worker, employer | P3 |
| `/dashboard/applications` | `dashboard/MyApplications.tsx` | `MyApplicationsScreen` | worker | P3 |
| `/dashboard/jobs` | `dashboard/MyJobs.tsx` | `MyJobsScreen` | employer | P3 |
| `/dashboard/jobs/new`, `/:id/edit` | `dashboard/JobForm.tsx` | `JobFormScreen(id?)` | employer | P3 |
| `/dashboard/jobs/:id/applicants` | `dashboard/Applicants.tsx` | `ApplicantsScreen(jobId)` + review sheet | employer | P3 |
| `/dashboard/favourites` | `dashboard/Favourites.tsx` | `FavouritesScreen` | employer | P3 |
| `/messages`, `/messages/:id` | `dashboard/Messages.tsx` | `ConversationsScreen`, `ChatScreen(id)` | worker, employer | P4 |
| `/notifications` | `dashboard/Notifications.tsx` | `NotificationsScreen` | signed in | P4 |
| `/account` | `dashboard/Account.tsx` | `AccountScreen` | signed in | P1 (basic) / P7 |
| `/admin` | `admin/Overview.tsx` | `AdminOverviewScreen` | admin | P6 |
| `/admin/users` | `admin/Users.tsx` | `AdminUsersScreen` + edit / create-worker sheets | admin | P6 |
| `/admin/verification` | `admin/VerificationQueue.tsx` | `AdminVerificationScreen` + `DocumentPreview` | admin | P6 |
| `/admin/jobs` | `admin/AdminJobs.tsx` | `AdminJobsScreen` + edit sheet | admin | P6 |
| `/admin/tenders` | `admin/AdminTenders.tsx` | `AdminTendersScreen` | admin | P6 |
| `/admin/reports` | `admin/Reports.tsx` | `AdminReportsScreen` | admin | P6 |
| `/admin/reviews` | `admin/AdminReviews.tsx` | `AdminReviewsScreen` | admin | P6 |
| `/admin/trades`, `/admin/locations` | `admin/NamedManager.tsx` | `AdminNamedScreen(table)` | admin | P6 |
| `/admin/inbox` | `admin/Inbox.tsx` | `AdminInboxScreen` | admin | P6 |
| `/admin/settings` | `admin/SiteSettingsPage.tsx` | `AdminSettingsScreen` | admin | P6 |

Shared web components → Android: `Header` → `SiteHeader` (logo, language, light / dark, bell, account menu); `MobileNav` →
`BottomBar`; the menu of `AdminApp` → `AdminHeader` + `AdminMenu`; `NotificationBell` → bell with badge in the header, opens the
list as a page; `AnnouncementBanner` → dismissible banner (hidden for the session, as on web); `ReportDialog` → `ReportSheet`;
`Footer` → at the end of the home page, and links on the account page; `States.tsx` → `RowSkeletons` / `CardSkeletons`,
`EmptyState`, `ErrorState(onRetry)`; `Pagination` → more rows as you scroll (`PagedRows`); `Money` → `formatDjf()`;
`TradeIcon` → `tradeIcon()` (§5.6); dialogs and sheets → `XnSheet`, `ConfirmDialog`.

### Bottom navigation (as `MobileNav.tsx`)

| Signed out | Worker / employer | Admin |
|---|---|---|
| Home · Jobs · Workers · Tenders · Log in | Home · Jobs · Workers · Tenders · Messages (dot when unread) · Dashboard | Home · Jobs · Workers · Tenders · Admin |

Until the redesign workers and employers had five entries without Tenders (question Q3); since then the bar is the website's.
It is not shown in a conversation or in the admin area.

---

## 2. Features by area

### 2.1 Auth and account — P1

- [x] **Login, one field**: phone *or* e-mail (`looksLikePhone`: no `@` and `normalizePhone` ≠ null) + password. Phone → `hamzamoud084+w<digits>@gmail.com`, then `signInWithPassword`. After login: admin → Admin tab, others → Dashboard, or the `next` destination. *P7: `next` is set by "log in" on job, worker and tender pages and by deep links to pages that need an account; only paths of this site are accepted.*
- [x] **Sign-up, worker** = phone + password + full name + terms only (web has **no** e-mail option for workers). Calls Edge Function `phone-account` `{action:"signup", phone, password, full_name, lang}` and then signs in with the mapped e-mail → Profile edit. *P1: lands on Dashboard with the welcome message; Profile edit arrives in P2.*
- [x] **Sign-up, employer** = e-mail sign-up (`auth.signUp`) with metadata `role, full_name, phone, lang, employer_type, company_name`. Phone is required (contact, not login). Company: company name (≥ 2) + optional registration document. If a session comes back: upload the doc to `documents`, insert `verification_documents(kind=company_registration)`, set `employer_profiles.registration_doc_path`. If not: "check your e-mail" screen. Detect "e-mail already registered" when `identities` is empty. *P1: everything except the optional document picker, which comes with the upload code in P2; until then the form shows the web's "send it later from Verification" note.*
- [x] Validation like the web: name 2–120, password ≥ 8 (≤ 72 server side), phone regex `^\+?[\d\s-]{6,20}$`, and for workers `normalizePhone` ≠ null.
- [x] **Edge Function error codes → messages**: `invalid_phone`→`validation.phone`, `weak_password`→`errors.weakPassword`, `invalid_name`→`validation.required`, `phone_taken`→`errors.phoneTaken`, `rate_limited`→`errors.rateLimited`, `forbidden`→`errors.forbidden`, `bad_request`/`method_not_allowed`/`generic`→`errors.generic`, no response → `errors.network`.
- [x] **Forgot password**: e-mail accounts only (`resetPasswordForEmail`, redirect `…/reset-password`). The screen shows the web hint that phone accounts must contact the platform (link to Contact).
- [x] **Reset password**: opened by the recovery App Link; wait for the recovery session (4 s timeout → "link invalid"), new password + confirm → Dashboard.
- [x] Never show the internal e-mail: Account / Admin show `phoneOfAccount(email)` (`+253 77 12 34 56`). *(Account done; Admin in P6.)*
- [x] **Account**: login (phone or e-mail), role, language, theme (light / dark / **follow system**, the last is app-only), change password (+ confirm), log out.
- [x] Language change writes `profiles.preferred_language` and auth metadata `lang` (as `useAuth.tsx`). The app never writes `so`; a profile that has `so` is shown in French.
- [x] Session persisted (supabase-kt's default session storage, excluded from backups), auto refresh, profile + `is_admin()` loaded after sign-in. *Worker / employer sub-profiles load with the screens that use them (P2/P3).*

### 2.2 Public — P2

- [x] **Home**: hero with Jobs / Workers tabs + trade + location pickers → search; signed-out CTAs "I'm a worker / employer"; stats card (`public_stats`: workers, open_jobs, verified_workers, completed_jobs); How it works (3 worker + 3 employer steps); popular trades (top 8 by workers + open jobs from `trade_job_counts`, tap → Workers filtered); featured workers (`worker_directory` ordered verified ↓, rating ↓, reviews ↓, 6); latest jobs (6 open + approved); latest 3 open tenders + "Post a tender"; orange CTA; announcement banner. *P2: done; tapping a tender or "Post a tender" opens the website until the tender screens arrive in P5.*
- [x] **Jobs list**: only `status=open` and `is_approved`; search on title/description (debounced 400 ms, `%,()` stripped as on web); filters trade, location, pay type (daily / fixed); newest first; page 12; result count; "clear filters"; empty state differs with / without filters. Employers get a "Post a job" action. *P2: done except the employer "Post a job" action (P3, with the job form).*
- [x] **Job detail**: trade, status, "pending approval" note for the owner, posted ago, pay (per day or fixed), location, workers needed, start date ("flexible"), duration (plural days/weeks/months), description, employer card (company name when company, Verified badge, type). Owner: "View applicants", "Edit". Signed out: sign-up / log-in (with `next`). Report (not owner). Share link. *P2: done for everyone; the owner's "View applicants" / "Edit" and the worker's Apply come in P3.*
- [x] **Workers directory** (`worker_directory`): trade (`trade_ids` contains), location, min experience (1/3/5/10), min rating (3/4/4.5), available only, verified only; sort rating (default) / experience / daily rate low→high (nulls last) / newest; page 12.
- [x] **Worker detail**: cover, avatar, name + Verified, main trade, rating stars + count, location, years, bio, other trades, portfolio grid + full-screen viewer, daily rate or "on request", availability, certificates (title, issuer · year), member since, visible reviews (up to 50, with employer, job title, comment). **Phone / WhatsApp only when signed in** (`profiles.phone, whatsapp` — anon has no column grant). Call link for any signed-in viewer except self. Employer actions: Message, WhatsApp (pre-filled text `workers.waText`), favourite toggle. Signed out: "Log in to contact". Own profile: "Edit profile". Report (not self). Share.
- [x] **About**, **Terms**, **Privacy** (6 sections each, text from i18n).
- [x] **Contact**: name 2–120, e-mail ≤ 200, optional phone, message 5–4000 → `contact_messages`. Server limit 3 / e-mail / hour and 30 / hour site-wide (error "contact rate limit exceeded" → `errors.rateLimited`). Shows contact e-mail, phone, WhatsApp, address from `site_settings`.

### 2.3 Profiles and uploads — P2

- [x] **Avatar**: pick (Photo Picker), compress to WebP (≤ 0.3 MB, ≤ 512 px, quality 0.8), upload `avatars/<uid>/<epochMs>-<rand6>.webp` (`cacheControl 31536000`, no upsert), save public URL in `profiles.avatar_url`, delete the old file.
- [x] **Worker profile**: full name, phone (required), WhatsApp, location, main trade (required), secondary trades (chips, main excluded; saved by delete-all + insert in `worker_trades`), years 0–60, daily rate 0–1 000 000, availability, bio ≤ 1000, certificates (≤ 20; title 2–120, issuer ≤ 120, year 1950–2100) stored as JSON.
- [x] **Portfolio**: up to 12 photos, multi-pick, WebP ≤ 0.6 MB / 1600 px, URLs in `worker_profiles.portfolio_photos`, delete removes the file.
- [x] **Employer profile**: employer type, company name (required for companies, ≤ 160), contact / full name, phone, WhatsApp, location, description ≤ 1000, note + link to Verification for companies. *P2: the Verification link opens the dashboard until the Verification screen arrives in P3.*
- [x] "View public profile" for workers. The save bar lies under the page; only the fields that were changed are sent.

### 2.4 Worker — P3

- [x] **Apply** from job detail with a message ≤ 1000 (only if job is open and user not suspended). Server forces `status=sent`; `job_not_open` → `errors.jobNotOpen`.
- [x] After applying: "already applied", status badge, "Message employer" (`get_or_create_conversation(employer, job)`), **Withdraw** (delete) unless accepted.
- [x] **My applications**: tabs All / Sent / Viewed / Accepted / Rejected with counts; job status badge when not open; employer (company name first), location, pay; "Message employer"; "job removed" when the job is gone.
- [x] **Worker dashboard**: availability switch; stats (applications sent, accepted, unread messages → Messages, reviews → public profile); 5 recent applications; 4 suggested open jobs in the main trade (or "set your trade"); profile strength % from 6 checks (photo, trade, location, bio > 20 chars, ≥ 1 portfolio photo, verified); buttons Edit profile, Get verified (if not), Browse tenders; rating card when reviews > 0.

### 2.5 Employer — P3

- [x] **Job form** (new / edit): title 3–120, trade (required), location (required), description 10–4000 (DB max 4000), workers 1–500, start date, duration 1–1000 + unit, pay type, amount 0–100 000 000, status. Insert sets `employer_id`; server decides `is_approved` from `require_job_approval`. Toast: published / submitted for review / updated. Pre-approval note when the setting is on. Disabled when suspended.
- [x] **My jobs**: status, "pending approval", "N new applicants" (status `sent`), trade · location · pay, age; menu: view, edit, change status (open / filled / closed / completed), delete with confirmation; applicants button with count.
- [x] **Applicants**: opening the list marks every `sent` application as `viewed` (worker gets notified). For each: avatar, name, Verified, status, trade · years, rating, message, age; Accept / Reject (hidden once job completed); Message; WhatsApp (from `profiles.whatsapp` or phone); "Mark job completed" (confirm) when ≥ 1 accepted; after completion: "Rate" per accepted worker, or "Reviewed ★N". Empty state links to Workers filtered by the job's trade.
- [x] **Review**: 1–5 stars + comment ≤ 1000, once per (job, worker); `review_not_allowed` → `errors.reviewNotAllowed`.
- [x] **Employer dashboard**: Post a job, Find workers, My tenders *(opens the website until P5)*, Get verified / Verified chip; stats (open jobs, new applicants, unread messages, favourites); 6 latest jobs with applicant counts and total applications.
- [x] **Favourites**: list in saved order (`favourites` → `worker_directory`), toggle on worker detail.
- [x] Employers can call / WhatsApp / message workers (see 2.2).

### 2.6 Verification — P3

- [x] Kinds: worker → ID, certificate; employer → company registration, ID. File = image or PDF (Photo Picker + SAF), note ≤ 200. Images → WebP ≤ 1.5 MB / 2000 px; PDFs uploaded as-is; bucket limit 5 MB.
- [x] Upload to `documents/<uid>/…`, insert `verification_documents`; for company registration also set `registration_doc_path`.
- [x] List my documents with status, date, note, rejection reason; delete while pending (row + file).
- [x] Verified banner once approved; Verified badge everywhere (`is_verified`).

### 2.7 Messaging — P4

- [x] Conversation list: other party (avatar, name), last message or job title, time ago, unread count per conversation (bold), newest first.
- [x] Chat: day separators, bubbles (mine / theirs, RTL-aware corners), time, ✓ sent / ✓✓ read, body 1–2000, send disabled when suspended, link to worker profile (employer side) and to the job.
- [x] Opening a chat with unread incoming messages calls `mark_conversation_read`.
- [x] Start a chat from worker detail, job detail (after applying), My applications, Applicants → `get_or_create_conversation(p_other, p_job)`. `invalid_participants` / `account_suspended` mapped.
- [x] Realtime (one channel per user, as `useRealtimeSync`): `messages` INSERT, `conversations` *, `notifications` * filtered by `user_id`. Unread total badge from `unread_message_count`.
- [x] Loads last 500 messages (web) → app pages older messages on scroll.
- [x] A message that cannot be sent stays in the conversation ("Not sent", send again / delete) and is sent by itself when the network is back.

### 2.8 Notifications — P4

- [x] Types and text / destination exactly as `lib/notifications.ts`:
  `application_new` → Applicants of the job · `application_status` → My applications · `message_new` → Chat ·
  `review_new` → Profile edit (worker; the website links `/dashboard/profile`) / Dashboard · `verification_approved` / `verification_rejected` (with reason) → Verification ·
  `tender_bid` → My tenders *(website until P5)* · unknown → Notifications.
- [x] Bell badge (unread count, "9+"; counted on the server, the website counts its last 30), list with unread highlight, tap = mark read + open, mark all read, delete one.
- [x] Realtime refresh while the app is open (the channel closes when the app goes to the background and reopens with fresh counts; one that the server has closed or refused is joined again, see `LiveConnection`; what happened until the server reports that it listens is asked for once). (No system push until the FCM phase.)

### 2.9 Reports — P4

- [x] Report a user, job or tender: reason (spam, fraud, inappropriate, fake_profile, other) + details ≤ 1000. Signed-out tap → Login. Hidden on own items. *Users and jobs in P2, tenders in P5.*

### 2.10 Tenders — P5

- [x] **List**: approved only; status filter Open (default) / Awarded / Closed / All; trade; location; page 12; "how it works" box; "Post a tender".
- [x] **Post without an account** via `create_tender`: title 5–140, description 20–4000, trade (optional, "any trade"), location (required), budget min / max (min ≤ max), deadline, contact name 2–120, phone (required), WhatsApp, e-mail; hidden honeypot `p_website` (never filled by the app UI; kept so the RPC signature matches). Signed-in users get name / phone / WhatsApp / e-mail / location pre-filled (internal phone-login e-mail never pre-filled).
- [x] Errors: `tender_rate_limited` (3 / phone / 24 h, 3 / e-mail / 24 h, 10 anonymous / hour site-wide), `account_suspended`, `spam_detected` → generic.
- [x] **Posted screen**: live vs "waiting for approval" text; manage link `https://xirfadnet.com/tenders/manage/<token>`; copy, send to myself on WhatsApp, open manage screen. Token saved in DataStore (max 20, newest first, as the web's `localStorage`).
- [x] **Manage by token** (`get_tender_by_token`, refresh every 60 s): private-link notice; status, pending badge + note; actions View public (if approved), Mark awarded / Close (if open), Reopen (if not open), Delete (confirm → forget token); quotes sorted newest / cheapest; each quote: name (company first), Verified, trade or "company", rating, amount, duration, message, age, Call, WhatsApp. Opening a valid link re-saves the token.
- [x] **Detail**: status, quote count (`tender_bid_count`), pending note, budget text (range / up to / from / open), location, trade, deadline, description, contact name; phone, e-mail, WhatsApp **only signed in**; Report.
- [x] **Quote** (worker, or employer of type company, not suspended, not own tender, tender open): amount ≥ 0 (required), duration days ≥ 1, message ≤ 2000; send, edit (update), withdraw (delete). `tender_not_open`, `own_tender` mapped.
- [x] **My tenders**: own tenders from `my_tenders()` with status, pending, quote count, Manage; plus tenders saved on this phone that are not in the list ("saved on this device"); "My quotes" (workers and companies) with tender, amount, status.

### 2.11 Admin (only when `is_admin()` is true) — P6

- [x] Entry points (Admin tab, menu) hidden unless `is_admin()` RPC returns true; every admin screen re-checks it. The app never writes `role='admin'`.
- [x] Badges in admin navigation: pending verifications, pending jobs, pending tenders (`pending_tender_count`), open reports, unread contact messages.
- [x] **Overview** (`admin_stats(p_days=182)`): 5 figures (workers, employers, jobs + open, applications, sign-ups 7 d + 30 d); charts: sign-ups per week (workers / employers, area), activity per week (jobs / applications, bars), workers vs jobs by trade (top 10, horizontal), users vs jobs by location (top 10). Drawn with Compose; a tap shows the numbers; mirrored in Arabic.
- [x] **Users** (`admin_list_users`, 20 at a time, search debounced 400 ms, role filter): login shown as phone for phone accounts; Verified, suspended; open public profile (workers); **edit** name, phone, WhatsApp, location, role worker ↔ employer (owner row locked), Verified switch (writes `worker_profiles` / `employer_profiles.is_verified`), Suspended; **set password** (`admin_set_password`, ≥ 8); suspend / unsuspend; delete (`admin_delete_user`, confirm; `cannot_delete_self`); **create phone worker** (`admin_create`); **CSV export** (all matching users, translated headers, BOM).
- [x] **Verification queue**: tabs pending (oldest first) / approved / rejected; user, role, kind, date, note, reason; preview through a 120 s signed URL (image in-app; PDF with `PdfRenderer`, plus "open in another app"); approve; reject with reason ≥ 3 chars (≤ 300).
- [x] **Jobs**: search title, status filter, approval filter, 20 at a time; approve / un-approve, close, view, edit (title, trade, location, pay, workers, status, description), delete; CSV export.
- [x] **Tenders**: tabs pending / approved / all; contact details, anonymous badge, quote count; approve / un-approve, close, view, delete; CSV export.
- [x] **Reports**: tabs open / resolved / dismissed; reason, reporter, target (user / job / tender, "deleted" if gone), details, admin note; actions suspend user, hide job/tender (= `status closed` + `is_approved false`), resolve, dismiss (saves the note), reopen.
- [x] **Reviews**: tabs all / low (≤ 2★) / hidden; hide / show, delete (confirm). Ratings recalculate in the database trigger.
- [x] **Trades / Locations**: list (inactive badge), active switch, add / edit names FR / EN / AR (+ SO, see §6), icon (trades, 14 icons) or region (locations, 7 regions), sort order, slug auto-generated from the English name. Reorder = edit the sort order field (as on web).
- [x] **Site settings**: contact e-mail, phone, WhatsApp, address; announcement on/off + FR / EN / AR text; job pre-approval; tender pre-approval.
- [x] **Contact inbox**: newest first (300), new badge, mailto / tel links, mark read / unread, delete.
- [x] CSV files are written to the cache dir and shared through the Android share sheet (FileProvider).

### 2.12 Suspended users (server rules, mirrored in the UI)

Server blocks for `is_suspended`: posting jobs, applying, sending messages, starting conversations, reviewing, quoting,
creating tenders while signed in. Suspended profiles and their jobs are hidden from the public. The app shows a clear
banner on Dashboard / Account and disables the matching buttons, and still maps the server errors if a stale screen tries.

---

## 3. Data access (what the app calls, nothing re-implemented)

| Purpose | Call |
|---|---|
| Lists / details | PostgREST `select` on `jobs` (with `employer:profiles!jobs_employer_id_fkey(...)` embed), `worker_directory`, `tenders` (public vs signed-in column lists), `reviews`, `applications`, `favourites`, … |
| RPCs | `public_stats`, `trade_job_counts`, `get_or_create_conversation`, `mark_conversation_read`, `unread_message_count`, `admin_stats`, `admin_list_users`, `admin_delete_user`, `is_admin`, `create_tender`, `get_tender_by_token`, `update_tender_by_token`, `delete_tender_by_token`, `my_tenders`, `tender_bid_count`, `pending_tender_count` |
| Edge Function | `phone-account`: `signup`, `admin_create`, `admin_set_password` |
| Storage | `avatars`, `portfolio` (public URLs), `documents` (signed URLs for admins) |
| Realtime | `messages`, `notifications`, `conversations` (already in the `supabase_realtime` publication) |

Tender columns: anonymous users can only select `id, title, description, trade_id, location_id, budget_min, budget_max,
deadline, contact_name, status, is_approved, created_by, created_at, updated_at`. Selecting `*` as anon fails, so the app
uses the same two column lists as `lib/supabase.ts`.

## 4. Business rules to keep identical (from SQL + web)

| Rule | Value |
|---|---|
| Job title / description | 3–120 / web 10–4000 (DB ≤ 4000) |
| Workers needed / duration | 1–500 / > 0 (web 1–1000) |
| Application message / review comment / report details | ≤ 1000 |
| Rating | 1–5, one review per (job, worker), only completed job + accepted worker |
| Message body | 1–2000 |
| Tender title / description | 5–140 / 20–4000 |
| Tender contact phone (DB) | `^\+?[0-9 -]{6,20}$` |
| Quote amount / duration / message | ≥ 0 / 1–3650 days / ≤ 2000 |
| Worker bio / employer description | ≤ 1000 |
| Years of experience | 0–60 |
| Contact form | name 2–120, e-mail ≤ 200, message 5–4000 |
| Password | 8–72 |
| Phone accounts | `normalizePhone`, `formatPhone`, `hamzamoud084+w<digits>@gmail.com` (ported 1:1, unit-tested against the web examples) |
| Status machines | application sent → viewed → accepted / rejected · job open / filled / closed / completed · tender open / awarded / closed · document pending / approved / rejected · report open / resolved / dismissed |

## 5. Cross-cutting

### 5.1 i18n pipeline — P1
- [x] Gradle task `generateI18n` (buildSrc) reads `fr.json`, `en.json`, `ar.json` (copied into `i18n/web/` by `scripts/sync-web-i18n.sh`, the web commit is in `i18n/web/SOURCE.txt`) and writes `values/`, `values-en/`, `values-ar/` `strings.xml`.
- [x] Key `home.hero.title` → `home_hero_title`. `{{name}}` → `%1$s` (arguments in alphabetical order of their names, checked across languages; a generated `Txt` object gives typed functions such as `Txt.notif_applicationNew(job, worker)` so the order can't be mixed up). i18next plurals `_zero/_one/_two/_few/_many/_other` → `<plurals>` (French uses `one/many/other`, Arabic all six).
- [x] App-only strings (follow-system theme, offline / retry, share, "open in another app", CSV shared, …) live in `i18n/app/{fr,en,ar}.json` and go through the same generator.
- [x] Build fails if a key is missing in one language, if placeholders differ, or if a Kotlin `R.string` reference has no key (compile error). Lint `HardcodedText` set to error.
- [x] Somali (`so.json`) is not imported.

### 5.2 RTL
- [x] `supportsRtl`, Compose `LayoutDirection` from locale; directional icons auto-mirrored (back, send, arrow, logout — same list as the web's `rtl-flip`); phone numbers, e-mails, amounts and the manage link forced LTR (`dir="ltr"` on web). *Phone numbers, e-mails, logins and the manage link use a left-to-right text direction everywhere they are shown. Arabic amounts use Arabic-Indic digits and the Arabic thousands separator (no spaces), which keep their order in right-to-left text, so they need no override.*

### 5.3 Formatting
- [x] Money: `common.djf` template ("{{amount}} FDJ" in French) with locale number format (fr, en-GB, ar-DJ) + `common.perDay`. Dates: medium style; relative "time ago" like `timeAgo`.

### 5.4 Offline / performance
- [x] **Copies on the phone** (Room, one JSON document per list): trades, locations, site settings; the home page and the beginning of the public lists; for the signed-in user the own profile, documents, jobs, applicants, applications, saved workers, conversations with their last messages, notifications, tenders and quotes; for admins the figures and the beginning of the admin lists. Pages open with them at once and refresh behind them. Copies of a user are removed at sign-out, never shown to somebody else, and never replace a refusal of the server; the database is excluded from backups. Public copies hold no phone numbers.
- [x] **Loading** (`core/load`): data is asked for again when it is older than 30 s, was changed in the app or could not be loaded before; the lists of the last filters stay in memory; a job, worker or tender opens with the row of its list. Requests of a page run side by side, and each part has its own placeholder, error and retry.
- [x] **Actions** show at once and are taken back when refused, are sent once however often they are tapped, and are finished and reported also when the page is left.
- [x] Placeholders, pull-to-refresh, offline banner and retry on every list. Coil 3 loads images at the size they are shown, four at a time, and keeps them on the phone.

### 5.5 Deep links and sharing — P7
- [x] App Links (`autoVerify`) for `https://xirfadnet.com` (host from `SITE_URL`): `/jobs/{id}`, `/workers/{id}`, `/tenders/{id}`, `/tenders/new`, `/tenders/manage/{token}`, `/reset-password`. Share buttons (job, worker, tender) build these URLs. Bad ids and unknown paths → `NotFoundScreen`. One parser (`DeepLinks`) maps every web route of §1, so `next` can point at any of them; pages that need an account go through Login first.
- [x] `assetlinks.json` delivered in `docs/assetlinks.json` for `https://xirfadnet.com/.well-known/assetlinks.json`, with placeholders for the Play App Signing, upload and debug SHA-256 (see README → App Links). Not deployed by me.
- [x] **Account deletion request** (Q4 a): Account → "Request account deletion" → confirmation → `contact_messages` insert (user id, login, role, optional reason ≤ 1000). Not shown to admins. Admin inbox hides the internal login address of phone accounts.
- [x] **Account** footer links (About, Contact, Terms, Privacy) as the website's footer.

### 5.6 Trade icons
The Lucide names stored in `trades.icon` are drawn with the same Lucide icons as on the website (`TRADE_ICONS` in `Badges.kt`, paths in
`ui/theme/Lucide.kt`); an unknown name shows the hammer (as web). The admin icon picker offers exactly the website's 14 keys.

### 5.7 Brand
Navy `#0a2d6e`, orange `#fd8502`; orange only for the main action of a page. Colours of light and dark from the website's `src/index.css`.
Logos copied unchanged from the website; adaptive icon + SplashScreen API from `icon-512.png`. Fonts: Libre Franklin for Latin letters and
IBM Plex Sans Arabic for Arabic, merged into `XirfadNet Sans`. Photos: the website's (sources in the README).

---

## 6. Web ↔ app differences (decided, will also go in the README)

1. **Somali** is not shipped. `*_so` columns are left as they are. In the admin trades/locations editor the web requires a Somali name; the app has no Somali field: on **add** it copies the French name into `name_so` (column is `NOT NULL`), on **edit** it leaves `name_so` unchanged. Announcement `announcement_so` is never touched.
2. **Theme**: web has light/dark only; the app adds "follow system" (default).
3. **Lists** load more as you scroll instead of numbered pages (same order; 12 rows at a time, 20 in the admin area).
4. **Notifications** list is paged; web shows the last 100.
5. **Chat history** pages older messages; web loads the last 500.
6. **Bottom bar**: the same as on the web since the redesign, but not shown in a conversation.
7. **Tender manage link** is `https://xirfadnet.com/tenders/manage/<token>` (web uses its `VITE_SITE_URL`, currently `https://thegreathamza.github.io/XirfadNet`). See Q1.
8. **PDF preview** (admin) uses Android `PdfRenderer` instead of an iframe.
9. **CSV export** goes to the share sheet instead of a browser download.
10. **No in-app account deletion** on the web. See Q4 (Google Play requires one).
11. **Unsent messages** wait on the phone and are sent by themselves; on the web the text stays in the field.
12. **Deleting** a profile photo, a verification document or a contact message asks first.
13. **Saved tender links** are listed on the tenders page for people without an account.
14. **Charts** of the admin overview run from right to left in Arabic; on the web they stay left-to-right.

## 7. Backend items that need your approval 🔒 (nothing applied)

| # | Item | Why | When |
|---|---|---|---|
| B1 | Make sure `https://xirfadnet.com/reset-password` and `https://xirfadnet.com/login` are in **Auth → URL Configuration → Redirect URLs** (settings change, no SQL) | The app sends these as `redirectTo` / `emailRedirectTo`, like the web does with its own site URL. If they are not allowed, Supabase sends the user to the Site URL instead, and the reset link opens the home page rather than the reset screen. I could not check this list read-only. | P1 — waiting for your "yes" (or tell me it is already there) |
| B2 | Additive RPC `delete_my_account()` (deletes `auth.users` row of the caller, refuses the owner) | Google Play account-deletion policy | P7, only if you choose it in Q4 |
| B3 | `device_tokens` table + `send-push` Edge Function / webhook for FCM | Push notifications | Phase 2 push, SQL and code shown first |

## 8. Questions (answered 2026-12-09)

- **Q1 – Domain:** the site is live at `https://xirfadnet.com`; the app uses it for links (`SITE_URL`, can be changed in `local.properties`).
- **Q2 – Repository:** use `ThegreatHamza/XirfadnetAndroid`.
- **Q3 – Bottom bar:** approved (Home · Jobs · Workers · Messages · Dashboard for signed-in users). Replaced by the website's six entries with the redesign of 2026-12-25.
- **Q4 – Account deletion:** option (a), a "Request account deletion" form that writes to `contact_messages` (P7, no backend change). B2 is dropped.

## 9. Build environment note

The session now runs in the `android-app-builder` environment, which can reach `dl.google.com`: the Android SDK (platform 37.2, build-tools 37) is installed in the container and every phase's debug APK is built here. CI builds it again in GitHub Actions.
