# Collective

[![CI](https://github.com/Letlhogonolo-Kgatshe/collective/actions/workflows/ci.yml/badge.svg)](https://github.com/Letlhogonolo-Kgatshe/collective/actions/workflows/ci.yml)

**A campus marketplace, transport board and messaging app for Cape Town students — built by students, for students.**

Built for the IIE **PROG7314 (Programming 3D)** Portfolio of Evidence — **Final POE** (version 1.0.0). What changed since the Part 2 prototype is in [RELEASE_NOTES.md](RELEASE_NOTES.md).
Native Android (Kotlin, Jetpack Compose, MVVM, Hilt) on Firebase.

## Demo video

Demo video on OneDrive: https://1drv.ms/v/c/2a750ce9fd96870b/IQC-3WC2xFySRb22O44PqtBnATGgic65yr3vV3LgCW4VhbM

## Contents

1. [What Collective does](#what-collective-does)
2. [Test accounts](#test-accounts)
3. [Final POE requirements — where to find them](#final-poe-requirements--where-to-find-them)
4. [Architecture](#architecture)
5. [The five user-defined features](#the-five-user-defined-features)
6. [Logging](#logging)
7. [Repository layout](#repository-layout)
8. [Getting started](#getting-started)
9. [Testing](#testing)
10. [Version control and CI/CD](#version-control-and-cicd)
11. [Multi-language support](#multi-language-support)
12. [Design audit](#design-audit)
13. [Play Store readiness](#play-store-readiness)
14. [Roadmap (final POE) and known limitations](#roadmap-final-poe-and-known-limitations)
15. [AI usage declaration](#ai-usage-declaration)
16. [References](#references)

---

## What Collective does

| Area | What a student can do |
|---|---|
| **Services** | Browse and search a marketplace of student services (tutoring, tech, design, errands), filter by category, and offer, **edit** or delete their own listings. Booking works like an appointment app: the provider's profile with rating, reviews and availability, a date strip and time slots, a **review & confirm** step, then a confirmation with the request's details. |
| **Transport** | Laid out like Uber: a full-screen map, the From/To search floating on top, and the rides in a **bottom sheet** that drags open. Two kinds of ride: **Route** = one-off trips on a set date (book a seat), **Carpool** = regular shared commutes on set weekdays (join). The map draws the **real road route** (OSRM) with its distance and driving time, and tapping a ride shows that ride's route. Only drivers the admin has **verified in person** can offer rides. Accepted bookings take a seat, full or departed rides can't be booked. |
| **Notifications** | Separate switches for booking requests, accepted/declined answers, new messages and new reviews, plus **departure reminders** (30 min / 1 h / 2 h before an accepted ride or booked slot - these fire even when the app is closed) and the driver's ride-full alert. Alerts from other people arrive while the app is running (see [known limitations](#roadmap-final-poe-and-known-limitations)). Tapping a notification opens the matching screen. |
| **Messages** | Chat with other students in live, per-person conversations; edit or delete their own messages; block or report someone. |
| **Home** | A planner-style dashboard: the next thing you've signed up for, a week strip with your plan for any day, and blocks for bookings waiting on you, rides on offer and quick actions. |
| **Profile** | Points and badges, ratings and transaction history - **Active** and **Past** tabs, with finished rides and services grouped under Past (accept, complete and rate bookings). **Settings** holds everything changeable: edit profile, password reset, blocked people, fingerprint sign-in, theme, language, ride search radius, notifications and reminders - with **Sign out** and **Delete account** as red buttons at the very bottom. |
| **Admin** | An admin account can view a directory of every registered student, review the reports students file, approve or reject drivers after the in-person check, and **revoke** a verified driver. |

The app is Cape Town–focused: seed data covers real campuses (UCT, CPUT, Stellenbosch, UWC, IIE Varsity College, IIE Vega) and destinations (CBD, V&A Waterfront, Century City, Camps Bay, Claremont…), and the map defaults to Varsity College's Newlands campus.

## Screenshots

| | | | |
|---|---|---|---|
| ![Login](docs/screenshots/01_LOGIN.png) | ![Home](docs/screenshots/02_HOME.png) | ![Services](docs/screenshots/03_SERVICES.png) | ![Transport](docs/screenshots/04_TRANSPORT.png) |
| Sign in with email, Google or fingerprint | Planner-style home | Services marketplace | Live map and rides |
| ![Messages](docs/screenshots/05_MESSAGES.png) | ![History](docs/screenshots/06_HISTORY.png) | ![Profile](docs/screenshots/07_PROFILE.png) | ![Settings](docs/screenshots/08_SETTINGS.png) |
| Messages | Transaction history | Points, badges and profile | Settings |
| ![Notification settings](docs/screenshots/09_NOTIFICATIONS.png) | ![Offer a service](docs/screenshots/10_OFFER_SERVICE.png) | ![Offer a ride](docs/screenshots/11_OFFER_RIDE.png) | ![Delete a message](docs/screenshots/12_DELETE_MESSAGE.png) |
| A switch for each kind of notification | Offer a service | Offer a ride, for verified drivers | Delete for everyone or for me |

## Test accounts

The seed script creates these accounts, all with the password you set as `SEED_PASSWORD` in `backend/.env`. Use the **admin** account to see the "All users" directory; any other account shows the normal student flows.

| Role | Email |
|---|---|
| **Admin** (moderation only - not a student or driver) | `admin@collective.test` |
| Normal user (verified driver) | `naledi.mokoena@collective.test` |
| Normal user (driver and provider) | `thabo.dlamini@collective.test` |
| Normal user (passenger) | `aisha.patel@collective.test` |

The seed is 6 students plus the admin - four verified drivers with their cars, one driver waiting for the admin's check - with 7 services, 14 rides on Cape Town / Western Cape routes (one trip already past), 24 bookings in every status, 13 written reviews and a few chats. The facts are in [`backend/src/seed/seedData.ts`](backend/src/seed/seedData.ts); everything that follows from them is worked out in [`backend/src/seed/plan.ts`](backend/src/seed/plan.ts) rather than typed in: ratings from the reviews, points and badges from an award ledger (same amounts and thresholds as the rules), seats left from the bookings holding one, slots on days each service is available, and timestamps that run in order. Dates are relative to when the seed runs. Admin access is enforced by `isAdmin()` in [`firestore.rules`](firestore.rules) and mirrored by `COLLECTIVE_ADMIN_EMAILS` in `android/gradle.properties` (which only controls whether the menu entry is shown).

**Single sign-on:** "Continue with Google" works with any Google account and creates a profile on first sign-in.

## Final POE requirements — where to find them

| Requirement | How it is met | Where |
|---|---|---|
| Register and log in with SSO | "Continue with Google" through Android's **Credential Manager** (`GetSignInWithGoogleOption`) → Firebase Authentication; first sign-in creates the user's profile. Email/password is also supported, with **Forgot password?** (Firebase reset email). | `ui/auth/GoogleCredentialSignIn.kt`, `ui/auth/LoginScreen.kt`, `data/repository/AuthRepository.kt` |
| Biometric authentication | **Sign in with fingerprint or face** on the Login screen (password kept encrypted with a biometric-bound Android Keystore key), plus an optional app lock on launch and after a minute away. | `security/BiometricCredentialStore.kt`, `security/AppLock.kt` |
| Settings menu | **Account** (profile, password, blocked people, fingerprint sign-in, app lock), **Appearance** (theme, language), **Transport** (ride search radius), **Safety** (verified driver, emergency contact) and **Notifications** (a switch per kind, departure reminder time). Every choice applies immediately and is remembered (DataStore, or the OS for language). | `ui/profile/SettingsScreen.kt`, `data/repository/SettingsRepository.kt` |
| Hosted API + database | Firebase Authentication and Cloud Firestore (hosted Google APIs) protected by security rules; the Express API in `backend/` (`POST /api/notify`) for push notifications, built and tested but not deployed for this submission; the Photon geocoding and OSRM routing REST APIs (Retrofit). See the note below. | `di/FirebaseModule.kt`, `firestore.rules`, `backend/`, `data/remote/` |
| Offline mode with sync | Firestore's on-device persistence serves saved data and queues offline writes, uploading them on reconnect; an offline banner and "Sending…" on messages. | `di/FirebaseModule.kt` |
| Real-time notifications | Notifications for booking requests, answers, messages and reviews while the app is running, plus departure reminders (WorkManager, also when the app is closed) and ride-full alerts. Firebase Cloud Messaging for alerts when the app is closed is built and tested, but inactive because the backend isn't deployed. | `notifications/`, `backend/src/controllers/notify.controller.ts` |
| Two South African languages | Afrikaans and Setswana alongside English, switchable at runtime. | [Multi-language support](#multi-language-support) |
| Production assets | Custom adaptive launcher icon, clasping-hands logo, system splash and a one-time launch animation. | `res/mipmap-*`, `res/drawable/`, `ui/components/HandsAnimation.kt` |
| User-defined features | Five implemented — see below. | [The five user-defined features](#the-five-user-defined-features) |
| Input validation without crashing | Password policy, empty-field and phone checks, repository-level validation, and friendly, translated error messages. | `ui/auth/RegisterViewModel.kt`, `ui/components/ErrorText.kt` |
| Logging | `android.util.Log` across lifecycle, auth, data and notifications. | [Logging](#logging) |
| Unit tests + GitHub Actions | 126 Android unit tests and 111 backend tests, run by GitHub Actions on every push. | [Testing](#testing), `.github/workflows/ci.yml` |
| Release notes | Every change since the prototype, with the innovative features marked. | [`RELEASE_NOTES.md`](RELEASE_NOTES.md) |
| Signed production APK | Release signing from `local.properties` (the keystore never enters git), R8 shrinking. | [Getting started](#getting-started) step 11 |
| Store listing, privacy policy, screenshots | Ready-to-paste listing text, a POPIA privacy policy, Data safety answers and promotional screenshots. | [Play Store readiness](#play-store-readiness) |
| AI write-up | How AI was used, with citations. | [AI usage declaration](#ai-usage-declaration) |
| Technical referencing | Sources cited in the code where a documented pattern was followed, and listed below. | [References](#references) |

> **A note on the API requirement.** Following my lecturer's update to the brief — existing hosted APIs may be used instead of a self-built REST API — the app talks to Firebase directly. The Express API in [`backend/`](backend/) holds the push notification endpoint (`POST /api/notify`), which is built and tested but not deployed for this submission; it also seeds the database. Its Part 1 REST endpoints are kept, with their Jest suite, but are switched off by default because the Admin SDK they use bypasses the security rules.

## Architecture

```mermaid
flowchart LR
    subgraph App["Android app (Kotlin, Jetpack Compose)"]
        UI["Compose screens"] --> VM["ViewModels<br/>(StateFlow)"]
        VM --> Repo["Repositories"]
    end
    Repo -->|"Firebase Auth SDK"| Auth[("Firebase<br/>Authentication")]
    Repo -->|"Firestore SDK<br/>+ on-device cache"| DB[("Cloud<br/>Firestore")]
    Repo -->|"Retrofit (REST)"| Photon["Photon geocoding API"]
    UI -->|"osmdroid"| OSM["OpenStreetMap tiles"]
    Rules{{"firestore.rules"}} -.-> DB
    Repo -.->|"WorkManager → POST /api/notify"| API["backend/, not deployed<br/>(Express + Admin SDK)"]
    API -->|"reads the event"| DB
    API -->|"Firebase Cloud Messaging"| Push(["Push to the other<br/>person's phone"])
```

**Pattern: MVVM with Hilt.** Compose screens observe a ViewModel's `StateFlow`; ViewModels call repositories; repositories talk to Firebase and Photon. Hilt wires it together (`di/`). Repositories return a small `Resource<T>` wrapper (success / error / loading) so screens can render each state.

**Security lives in `firestore.rules`.** Because the app reads and writes Firestore directly, the rules are the authorization layer: you can only edit your own listings, only read bookings and messages you are a party to, cannot book or rate yourself, and only an admin can list every user or read reports. Anything that *earns* something must be backed by a document the rules can check, written in the same batch:

- **Points and badges** need a ledger entry `users/{uid}/awards/{ACTION_sourceId}` for a real service, ride or completed booking of yours — each pays out once, for exactly its fixed points, and badges are checked against the verified award counts.
- **Ratings** are `ratings/{bookingId}`: only the booker of a *completed* booking can rate, once.
- **Bookings** only move forward (Pending → Accepted/Declined, Accepted → Completed), and only the provider/driver moves them. Accepting a ride booking takes a seat in the same transaction; a full ride can't be booked; cancelling an accepted seat gives it back.
- **Messages** can't be sent between two people when either has blocked the other.

The rules must be published once (see [Getting started](#getting-started)) or every request is refused.

**Offline mode.** Firestore's on-device persistence (`PersistentCacheSettings`, enabled in `di/FirebaseModule.kt`) serves previously read data with no connection and queues writes made offline, uploading them on reconnect — even after an app restart. An app-wide banner shows when the device is offline, and chat messages still uploading show as "Sending…".

**Push notifications (built and tested, inactive in the submitted APK because the backend isn't deployed).** After a booking, an answer, a message or a review, the app queues a WorkManager job that calls the backend's `POST /api/notify` with the document's id and the user's Firebase ID token. The backend reads that document, checks the caller really wrote it, and sends a data-only Firebase Cloud Messaging push to the other person's phones (their tokens are kept on their profile). The phone builds the text in its own language and respects the notification switches in Settings. Each event is pushed once, the job waits for a connection (so offline actions are announced once they sync), and the in-app listeners and the pushes share their "already shown" keys, so nothing is shown twice (`notifications/PushSender.kt`, `notifications/CollectiveMessagingService.kt`, `backend/src/controllers/notify.controller.ts`).

**UI approach.** Material 3 components with Collective's own identity: solid brand violet (no gradients) on the hero headers, points card and your own chat bubbles; a drawn three-circle logo mark; an amber "Ember" accent for points and stars and "Mint" for completed things; violet-tinted surfaces; colour-coded category tiles and booking-status pills; rounder shapes and heavy, tightly-tracked headings (`ui/theme/`, `ui/components/BrandComponents.kt`). Primary actions sit in a bottom action bar within thumb reach (`DetailScaffold`, `BottomActionBar`), touch targets are large, and every destructive action asks for confirmation.

**Tech stack:** Kotlin 2.0.21 · Jetpack Compose (BOM 2024.09.02) · Navigation Compose · Hilt 2.51.1 · Firebase (BoM 33.1.2: Auth, Firestore, Messaging) · Credential Manager (Sign in with Google) · DataStore · Retrofit · osmdroid · AndroidX AppCompat (per-app language) · JUnit / MockK / Truth / Turbine · compileSdk 35, minSdk 26.

**Account security.** Settings → Account has **Sign in with fingerprint or face**, which adds a third option to the Login screen. For an email account the password is saved encrypted with an AES key in the Android Keystore that only unlocks after a strong biometric check and is destroyed if new fingerprints or a face are enrolled; for a Google account the fingerprint check signs straight back in to the same Google account. An optional **Also lock when the app reopens** asks for the fingerprint on launch and after a minute away ("Use password instead" signs out to Login). There is also **Delete account**. Deleting re-checks your password or Google account, removes your listings, bookings (returning accepted seats), sent messages and block list, wipes the personal details on your profile - leaving an anonymous record the rules lock, so ratings and points can't be reset by re-registering - and deletes the sign-in (`security/BiometricCredentialStore.kt`, `security/AppLock.kt`, `data/repository/AccountDeletionRepository.kt`).

**First-run introduction.** Three swipeable screens (services, safe lifts, points) before Login on a new install, replayable from Settings → About (`ui/onboarding/OnboardingScreen.kt`).

**Verified drivers and booking slots.** Drivers enter their car and licence expiry under Settings → Safety → Verified driver and bring their documents to campus; the admin checks them in person and approves in the app (Admin → Drivers), so no files are uploaded. Verified drivers get a badge and their car ("White VW Polo · CA 123-456") on ride cards, and the badge lapses when the licence expires. Only the admin can verify, and changing the car sends a driver back to "pending" (enforced in `firestore.rules`). Service bookings ask for a date, time and optional note; a provider can't accept two slots within an hour of each other (`util/DriverVerification.kt`, `ui/services/BookingSlotDialog.kt`).

**Trip safety.** On an accepted ride, **Share trip** sends the driver's or passenger's name, number, route and time (plus your location) to WhatsApp/SMS through Android's share sheet. On the day of the ride an **SOS** button offers Call 112, Call 10111 (SAPS) and a ready-written text to the emergency contact saved in Settings → Safety (stored on the phone only). Nothing is dialled or sent without the user confirming in the dialler/SMS app (`ui/safety/TripSafety.kt`).

## The five user-defined features

| # | Feature | How it works | Key files |
|---|---|---|---|
| 1 | **Gamification** | Listing a service or offering a ride earns points, and so does a *completed* booking (both sides) — never just requesting one. Each payout is a ledger entry tied to its source document, so it pays once; the rules verify the source and amount. Badges (First Trade, Community Builder, Road Warrior, Five Star) are judged on the verified award counts. | `util/GamificationEngine.kt`, `UserRepository.awardGamification`, `ui/profile/ProfileScreen.kt` |
| 2 | **Record-keeping** | **Active** and **Past** tabs (finished bookings and departed trips grouped under Past, rides and services apart), each booking an order-style card with an outlined status pill and "2 hours ago". Filter by status (All / Pending / Accepted / Declined / Completed, with counts) and sort newest or oldest first. Every booking is a permanent record: "My bookings" (transaction history) and "Requests for me", where the provider/driver accepts, declines and completes requests. Accepting a ride booking takes a seat. Either party can delete a booking after confirming (an accepted seat is given back). | `ui/profile/HistoryScreen.kt`, `BookingRepository.kt` |
| 3 | **Driver / provider ratings** | After a booking is completed, its booker rates the provider/driver 1–5 stars with an optional written review (up to 300 characters) from their history; reviews show on service pages and a full Reviews screen — once per booking (`ratings/{bookingId}`). Stored as a running sum and count, so the average updates atomically. | `UserRepository.rateBooking`, `ui/profile/HistoryScreen.kt` |
| 4 | **In-app messaging** | Laid out like WhatsApp: a chat list with All / Unread chips, your ticks on your own last message, unread counts and short dividers; chats with date chips, bubbles with a light shadow and the time and ticks inside, and a pill composer on the chat's own background. Live conversations on Firestore snapshot listeners; the Messages list updates live, newest conversation on top; WhatsApp-style ticks (one = sent, two coloured = read); unread counts; "Sending…" while offline. Long-press a message for its actions: **edit** (only your latest message, while nobody has replied - and an edit that changes nothing isn't saved or marked "Edited"), **Delete for everyone** (your own) or **Delete for me** (any message, hidden only from you), or **report** someone else's; block or report a person from the chat menu (blocked people can't message you and leave your list). | `MessageRepository`, `SafetyRepository`, `ui/messages/` |
| 5 | **Categorised search & filtering** | Category chips and text search are both Firestore queries: each service stores `searchTokens` - fragments of its title, category and provider's name ("top" finds "Laptop", "thabo" finds Thabo's services) and word beginnings of its description - so a search is one indexed `array-contains` query over the whole collection. Results are ranked: title matches first. | `util/SearchTokens.kt`, `ServiceRepository.refreshServices` |

Paths are relative to `android/app/src/main/java/com/collective/app/`.

## Logging

The app uses the standard `android.util.Log` (one tag per class) so its lifecycle and state transitions can be followed in Logcat. Filter with `package:mine`, or by tag:

| Tag | What it shows |
|---|---|
| `CollectiveApp`, `MainActivity` | Startup and every activity lifecycle callback (including the recreate when the language changes) |
| `AuthGate`, `AuthRepository`, `LoginViewModel`, `RegisterViewModel` | Start destination, email / Google sign-in outcomes, first-time profile creation, validation rejections, sign-out — user IDs only, never emails, passwords or tokens |
| `GoogleCredentialSignIn` | The Credential Manager step of Google sign-in |
| `BookingRepository`, `ServiceRepository`, `RideRepository`, `MessageRepository`, `UserRepository` | Bookings created / accepted (seat taken) / completed / deleted, listings created / deleted, messages sent / edited / deleted / read, profile updates, award payouts and ratings |
| `SafetyRepository` | Blocks, unblocks and reports |
| `FirestoreSupport` | Writes queued offline, server acknowledgements that time out, and **every** Firestore failure with its error code |
| `NetworkMonitor` | Online ⇄ offline transitions |
| `LocationRepository`, `TransportViewModel`, `ServiceDetailViewModel`, `HistoryViewModel`, `ProfileViewModel`, `ChatViewModel` | Location lookups, seat requests, deletes, points claimed for completed bookings, role changes, message edits |
| `SettingsScreen`, `SettingsViewModel`, `SettingsRepository` | Language, theme and ride-radius changes; password reset; sign-out |

## Repository layout

```
.
├── android/                     Native Android app
│   └── app/src/
│       ├── main/java/com/collective/app/
│       │   ├── data/            models, Firestore mappers, repositories, Photon client
│       │   ├── di/              Hilt modules (Firebase, network)
│       │   ├── ui/              Compose screens + ViewModels (auth, home, services,
│       │   │                    transport, messages, profile, admin, navigation, components)
│       │   └── util/            GamificationEngine, NetworkMonitor, Resource, …
│       ├── main/res/            strings (en / af / tn), icons, xml config
│       └── test/                unit tests
├── backend/                     Node/TypeScript: Part 1 Express REST API + database seed script
│   ├── src/seed/                Cape Town sample data
│   └── tests/                   Jest tests
├── firestore.rules              Firestore security rules
└── .github/workflows/ci.yml     GitHub Actions pipeline
```

Each part has its own README: [`android/README.md`](android/README.md) and [`backend/README.md`](backend/README.md).

## Getting started

**Prerequisites:** Android Studio (recent), JDK 17, a Firebase project, and an Android phone (or emulator) running Android 8.0+.

1. **Clone** the repository and open `android/` in Android Studio.
2. **Firebase apps.** In the Firebase console, register an Android app for `com.collective.app.debug` (and `com.collective.app` for release builds).
3. **Sign-in providers.** Authentication → Sign-in method: enable **Email/Password** and **Google**.
4. **Debug SHA-1.** Run Gradle's `signingReport` (Gradle panel → app → Tasks → android) and add the debug SHA-1 to the `com.collective.app.debug` app under Project settings → Your apps.
5. **`google-services.json`.** Download it from that same page and save it as `android/app/google-services.json` — it is git-ignored, never commit it. (CI uses the placeholder `android/app/google-services.json.example`.)
6. **Google client ID.** The web client ID must be available as `default_web_client_id` — either supplied automatically by the downloaded `google-services.json`, or set in `res/values/strings.xml` (Authentication → Sign-in method → Google → Web SDK configuration).
7. **Publish the security rules.** Firestore Database → Rules → paste in [`firestore.rules`](firestore.rules) → **Publish**. Until then the app shows "The database refused this request…".
8. **Seed the database (optional, once).** In `backend/`, copy `.env.example` to `.env`, download a service-account key from Firebase (Project settings → Service accounts) to `backend/serviceAccountKey.json`, then `npm ci && npm run seed`. Both files are git-ignored. Data written by older app versions (search tokens, carpool days, past seeded trip dates) is upgraded with `npm run backfill` - safe to re-run.
9. **Run.** Select your device and press Run, then sign in with a [test account](#test-accounts) or Google.

10. **Push notifications (optional).** Deploy `backend/` with the Render Blueprint ([`backend/render.yaml`](backend/render.yaml)), giving it `FIREBASE_PROJECT_ID` and the service-account JSON as `FIREBASE_SERVICE_ACCOUNT_JSON`. Then add `COLLECTIVE_API_URL=https://<your-service>.onrender.com/` to `android/local.properties` and rebuild. Without it the app still works, with notifications only while it is running.
11. **Signed release APK.** Build → Generate Signed Bundle / APK creates a keystore (keep it, and its passwords, out of git). Add `COLLECTIVE_KEYSTORE_FILE`, `COLLECTIVE_KEYSTORE_PASSWORD`, `COLLECTIVE_KEY_ALIAS` and `COLLECTIVE_KEY_PASSWORD` to `android/local.properties` (see [`local.properties.example`](android/local.properties.example)); `./gradlew assembleRelease` then signs `app-release.apk`. Register `com.collective.app` in Firebase with the release key's SHA-1 (from `signingReport`) and download `google-services.json` again, or the release build stops at `processReleaseGoogleServices`.

Maps use OpenStreetMap and geocoding uses the free Photon API, so **no API keys are needed** for them.

## Testing

```bash
cd android && ./gradlew testDebugUnitTest      # 126 Android unit tests
cd backend && npm test                         # backend Jest suite (111 tests)
```

| Android test class | Covers |
|---|---|
| `FirestoreMappersTest` (10) | Document → model mapping: rating averages, defaults for missing fields, timestamp types, award counts, edited messages |
| `ConversationsTest` (4) | Building the Messages list: grouping, unread counts, self-message filtering, whose last message it was and whether it was read |
| `GamificationEngineTest` (15) | Badge unlock rules, point values, award ids, badges judged on verified award counts |
| `SearchTokensTest` (9) | The search index (title/name fragments, description prefixes), the query token, multi-word matching and ranking |
| `SaPhoneNumbersTest` (7) | The SA cellphone standard: accepted formats, network prefixes, refusing 088/landlines/toll-free, placeholders, input filtering |
| `LocationSuggestionsTest` (3) | Address suggestions show a name plus suburb/town; duplicates and unusable results dropped |
| `RideFullAlertsTest` (3) | When a driver's "ride full" notification fires (once per fill, not on app start) |
| `SeenTrackerTest` (7) | The notify-once rule for requests, answers, messages and reviews (nothing on the first look; once per accept/decline), and that a push and the in-app listener never show the same event twice |
| `ReminderTimesTest` (6) | When departure reminders go off: one-off trips and slots, carpools on their next running day, weekday default, start dates |
| `RouteRepositoryTest` (6) | OSRM road routes: parsing lon/lat, distance and time, the straight-line fallback when OSRM is down, the cache, the summary text |
| `HomePlanTest` (3) | Home's "Your plan": a carpool on each day it runs, accepted slots only, nothing past or beyond the week |
| `HistoryFilterTest` (9) | Transaction history: Active/Past tabs (finished and departed bookings grouped under Past), status filter, newest/oldest order, chip counts, only the booker rates, when Share trip and SOS show |
| `AppLockTest` (4) | When the biometric lock appears: cold start, after a minute away, never when off or signed out |
| `DriverVerificationTest` (6) | Verified-driver badge validity and licence expiry, plate format, the application form, car description, service time-slot clashes |
| `BookingTransitionTest` (3) | The booking lifecycle (Pending → Accepted/Declined → Completed only) |
| `PasswordValidationTest` (6) | The registration password policy |
| `ServicesViewModelTest` (5) | Category filtering, search, points for listing a service |
| `ServiceDetailViewModelTest` (3) | Loading, booking, no points until a booking is completed |
| `TransportViewModelTest` (7) | Points for offering a ride, seat requests, full rides, the Settings ride radius, the road route appearing and clearing, only verified drivers offering rides |
| `BrandContrastTest` (5) | WCAG contrast of the status, category and chat colours in both themes: 4.5:1 for text, 3:1 for icons |
| `ErrorMessagesTest` (5) | Errors from the data layer map to translated strings; the permission error speaks to the user, not the developer |

The backend suite includes `notify.test.ts` (15): who may notify whom, one push per event however often the app retries, expired tokens removed, failed sends retried, rate limiting, and 400/413 for malformed or oversized requests.

The security rules were also checked against the Firestore emulator with Firebase's `@firebase/rules-unit-testing` (103 allow/deny cases: award farming, double ratings, booker self-completion, full rides, seat returns, blocking, report access, phone numbers, no-change edits, delete-for-me, account deletion, written reviews, driver verification, booking slots, rides from verified drivers only, the admin revoking a driver, editing a service, and the notification listeners' queries).

## Version control and CI/CD

**Workflow.** All work lives on `main` on GitHub (no ZIP uploads), committed in small, feature-scoped commits with [Conventional Commits](https://www.conventionalcommits.org/)-style messages — `feat(android): …`, `fix(…)`, `chore(…)`, `ci(…)`, `docs: …`, `test(android): …`, `feat(backend): …` — so the history reads as a changelog. The `main` branch is protected against force-pushes.

**GitHub Actions** ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) runs on every push, on any branch, and on every pull request to `main`, as two jobs:

| Job | Steps |
|---|---|
| **Backend** (Node 20) | `npm ci` → lint → TypeScript type-check → Jest tests → build |
| **Android** (JDK 17, Ubuntu) | Set up JDK and Android SDK (`platform-tools`, `platforms;android-35`, `build-tools;35.0.0`) → cache Gradle → copy the placeholder `google-services.json` → make `gradlew` executable → `./gradlew testDebugUnitTest` → upload the test report as an artifact |

The real `google-services.json` is a per-developer secret, so CI swaps in a checked-in placeholder that has entries for both the release and debug package names. That is enough to compile and unit-test; it is not a real Firebase project, so anything needing a live round-trip is verified manually on a device.

## Multi-language support

English, **Afrikaans** and **Setswana** (two official South African languages), switchable at runtime from **Settings → Appearance → Language** (applies immediately). The app uses Android's per-app language API, so the choice is remembered across restarts. Translations live in `res/values-af/` and `res/values-tn/`.

## Design audit

The app was reviewed from its source against the [Impeccable](https://github.com/pbakaus/impeccable) design guidelines: its Android, native-audit and quality-floor references (Material 3 conformance, WCAG contrast, touch targets, theming, adaptivity and copy). It scored 12/20, and these fixes followed:

| Finding | Fix |
|---|---|
| Status and category colours failed text contrast on white (Ember 1.8:1, Mint 2.2:1, Sky 2.6:1, Coral 2.8:1) | The bright hue stays for borders and tints; text and small icons use a deeper tone of it on the light theme (all 4.5:1 or better) and a lighter violet on the dark one (`ui/theme/Tokens.kt`, checked by `BrandContrastTest`) |
| Two splash screens on Android 12+: the system one, then a 2-second custom one on every start | One system splash with the hands logo (`core-splashscreen`); the clasping-hands animation plays once per install, and never when animations are turned off |
| The phone's Back gesture closed Review & Confirm and Delete account part-way through | `BackHandler` steps back one stage, like the on-screen arrow |
| Cards disappeared into the dark background; Home's blocks were fixed, light-only colours | `cardSurface()` and `homeBlockColors()` give each theme its own surface and block colours |
| Developer text ("publish firestore.rules") and English-only errors reached users | Errors are mapped to English, Afrikaans and Setswana strings when shown (`ui/components/ErrorText.kt`); raw exception text is logged, never shown |
| The Transport map rebuilt every marker on each keystroke | Overlays redraw only when what they show has changed |
| Tablets and landscape got a stretched phone layout | A navigation rail from 600dp wide, Transport's rides beside the map in landscape, and content capped at 720dp |
| Smaller items | 48dp rating stars; the week strip read out by TalkBack ("Wednesday 7, 2 bookings"); full-white times in your own chat bubbles; skeleton rows instead of spinners; empty screens that say what to do next; one tap target per service card; availability on its own line instead of a cut-off tile |

Still to do: a check on a real device in dark mode and at 1.3x font size. Brand violet as body text on the dark theme (the theme's primary colour) measures about 4.0:1; raising it would change how the filled buttons look, so it is left as a design decision.

## Play Store readiness

| Item | Status | Where |
|---|---|---|
| Signed release APK / App Bundle | Release signing reads the keystore from `local.properties`; `./gradlew assembleRelease` (APK) or `bundleRelease` (AAB) | [Getting started](#getting-started) step 11 |
| Store listing text | App name, short and full description, category, Play release notes | [`docs/store-listing.md`](docs/store-listing.md) |
| Privacy policy | Written for POPIA and Google Play's Data safety form | [`docs/privacy-policy.md`](docs/privacy-policy.md) |
| Data safety and content rating answers | Matching what the app collects | [`docs/store-listing.md`](docs/store-listing.md#app-content-forms) |
| Promotional screenshots | Taken on a phone; `01`–`08` are the Play Store set | [`docs/screenshots/`](docs/screenshots/README.md) |
| App icon (512 × 512) and feature graphic (1024 × 500) | Icon source in `android/app/src/main/ic_launcher-playstore.png` | [`docs/store-listing.md`](docs/store-listing.md#graphics-to-prepare) |
| Account deletion | In the app, Settings → Delete account | [Architecture](#architecture) |

## Roadmap (final POE) and known limitations

Still to come before a real Play Store release: the feature graphic, and publishing the privacy policy at a public URL.

Known limitations:
- With no server code of its own (Cloud Functions need Firebase's paid Blaze plan), award and rating writes still come from the app — but every one must match a document the security rules verify, so they can't be repeated or inflated.
- Search has no typo tolerance ("tutering" won't find "tutoring"), and description words match from their start only.
- Alerts from other people only arrive while the app is running. The Firebase Cloud Messaging code and the backend's `POST /api/notify` are built and tested, but the backend isn't deployed for this submission, so alerts with the app fully closed are inactive in the submitted APK. Deploying it and setting `COLLECTIVE_API_URL` turns them on ([Getting started](#getting-started) step 10). Departure reminders are fired by WorkManager on the phone itself, so they still arrive with the app closed.
- Road routes come from OSRM's free public demo server, which has no uptime guarantee and no live traffic; when it can't be reached the map falls back to a straight line with an estimated distance and time, marked "(estimate)".
- Network detection for phone numbers uses each prefix's original network; a ported number keeps its old prefix.
- The Afrikaans and Setswana translations are AI-assisted and have not been checked by a fluent speaker.
- Offline mode uses Firestore's built-in persistence rather than Room/SQLite, as approved by the lecturer. A screen never opened while online has nothing saved to show offline.
- Deleting a ride or service does not remove bookings that already point at it; either party can delete such a booking from their history.
- Address search relies on the public Photon service and may be rate-limited.

## AI usage declaration

**Tools.** Anthropic's Claude, used through Claude Code (Anthropic, 2026a; 2026b), and GitHub Copilot in the editor (GitHub, 2026).

**How I used them**
- **Checking the work against the brief.** 
- **Building from my designs.** I chose the features and the look, often with reference screenshots (WhatsApp's chat list, an appointment-booking app, Uber's map sheet). 
- **Debugging.** I pasted compiler errors, failing tests and Logcat output and asked for the cause - for example a chat bubble's shadow being clipped, and the chat scrolling to the wrong message once date chips were added.
- **Reviews.** A design review against the Impeccable checklist (contrast, dark theme, empty states, tablet layouts) and a security review of the rules, backend and app. I decided which findings to fix.
- **Copilot** for autocompletion and small syntax suggestions while typing.

**Example prompts**
- "Make my code more efficient, remove redundant section and combine related methods and files that share information."
- "Fix messages UI: draw inspiration from WhatsApp UI. "
- "Look at the rubric and see what's missing."

**How I checked the output.** Every change was compiled, run against the unit tests (126 Android, 111 backend) and CI, and tried in the app before it was merged. AI output was treated as a draft, not as finished work.

## References

Documentation followed for the main techniques, cited in the code where each is used (Harvard style; all accessed October 2026).

- Android Developers (2026a) *Show a biometric authentication dialog*. Available at: https://developer.android.com/identity/sign-in/biometric-auth
- Android Developers (2026b) *Android Keystore system*. Available at: https://developer.android.com/privacy-and-security/keystore
- Android Developers (2026c) *Authenticate users with Sign in with Google*. Available at: https://developer.android.com/identity/sign-in/credential-manager-siwg
- Android Developers (2026d) *Getting started with WorkManager*. Available at: https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started
- Android Developers (2026e) *Create and manage notification channels*. Available at: https://developer.android.com/develop/ui/views/notifications/channels
- Android Developers (2026f) *Per-app language preferences*. Available at: https://developer.android.com/guide/topics/resources/app-languages
- Android Developers (2026g) *App startup splash screen*. Available at: https://developer.android.com/develop/ui/views/launch/splash-screen
- Android Developers (2026h) *DataStore*. Available at: https://developer.android.com/topic/libraries/architecture/datastore
- Android Developers (2026i) *Dependency injection with Hilt*. Available at: https://developer.android.com/training/dependency-injection/hilt-android
- Android Developers (2026j) *Sign your app*. Available at: https://developer.android.com/studio/publish/app-signing
- Firebase (2026a) *Access data offline*. Available at: https://firebase.google.com/docs/firestore/manage-data/enable-offline
- Firebase (2026b) *Get started with Cloud Firestore Security Rules*. Available at: https://firebase.google.com/docs/firestore/security/get-started
- Firebase (2026c) *Perform simple and compound queries in Cloud Firestore*. Available at: https://firebase.google.com/docs/firestore/query-data/queries
- Firebase (2026d) *Send messages* (Firebase Cloud Messaging). Available at: https://firebase.google.com/docs/cloud-messaging/send-message
- Firebase (2026e) *Receive messages in an Android app*. Available at: https://firebase.google.com/docs/cloud-messaging/android/receive
- Firebase (2026f) *Best practices for FCM registration token management*. Available at: https://firebase.google.com/docs/cloud-messaging/manage-tokens
- Komoot (2026) *Photon geocoder*. Available at: https://photon.komoot.io/
- Project OSRM (2026) *OSRM API documentation*. Available at: https://project-osrm.org/docs/v5.24.0/api/
- Square (2026) *Retrofit*. Available at: https://square.github.io/retrofit/
- osmdroid (2026) *osmdroid wiki*. Available at: https://github.com/osmdroid/osmdroid/wiki
- W3C (2018) *Web Content Accessibility Guidelines (WCAG) 2.1: Contrast (Minimum)*. Available at: https://www.w3.org/TR/WCAG21/#contrast-minimum
- Bakaus, P. (2026) *Impeccable* [design review checklist]. Available at: https://github.com/pbakaus/impeccable
