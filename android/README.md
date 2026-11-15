# Collective (Android)

Native Android client for **Collective**, a student services marketplace,
transport/carpool board, and messaging app, built for the PROG7314
Programming 3D POE. Kotlin, Jetpack Compose (Material 3), MVVM + Hilt, with
Firebase Auth and Cloud Firestore used directly through the Firebase SDKs -
no server of our own in between (see the root `README.md`).

## Requirements

- Android Studio Ladybug (2024.2.1) or newer, which bundles a compatible
  Gradle/AGP toolchain
- JDK 17 (Android Studio's embedded JDK works)
- A physical device or emulator running API 26 (Android 8.0) or newer
- A Firebase project (Auth + Firestore) - see **Configuration** below

## Configuration

Two files are intentionally **not** committed (see `.gitignore`) because
they carry real credentials. Copy the provided examples and fill them in
before the first build:

1. **`app/google-services.json`** - copy from `app/google-services.json.example`.
   Get the real file from **Firebase console -> Project settings -> Your
   apps -> Android app (com.collective.app) -> google-services.json**. If no
   Android app exists yet in your Firebase project, add one with package
   name `com.collective.app` first.
2. **`local.properties`** - copy from `local.properties.example`. Android
   Studio usually writes the `sdk.dir` line for you on first open.
3. In Firebase console, enable **Authentication -> Sign-in method -> Email/
   Password** and **Google**.
4. Publish the Firestore security rules: **Firebase console -> Firestore
   Database -> Rules**, paste in `../firestore.rules`, then **Publish**.
   Without this every read and write is refused. Admin access (the "All
   users" page) is granted by email in `isAdmin()` in that file; keep it in
   step with `COLLECTIVE_ADMIN_EMAILS` in `gradle.properties`, which only
   controls whether the menu entry is shown.
5. In `app/src/main/res/values/strings.xml`, update
   `default_web_client_id` with your Firebase **Web client ID** (found in
   Firebase Console > Project Settings > General > Your Apps > Web App, or
   within the `oauth_client` array of the real `google-services.json`).

## Troubleshooting

### `java.lang.SecurityException: Unknown calling package name 'com.google.android.gms'`

This error occurs when Google Play Services cannot verify your app. Check:
1. **Package Name Mismatch**: The `debug` build uses `com.collective.app.debug`
   (due to `applicationIdSuffix` in `app/build.gradle.kts`). You **must**
   add both `com.collective.app` AND `com.collective.app.debug` as Android
   apps in your Firebase project, or the debug build will be rejected.
2. **SHA-1 Fingerprint**: Ensure you have added your debug SHA-1 key to
   the Firebase project settings. You can find it by running `./gradlew signingReport`.
3. **Placeholder JSON**: If you are still using the placeholder
   `google-services.json`, Firebase Auth will fail with security or
   configuration exceptions.

## Building & running

Once configuration is in place, open `android/` in Android Studio, let
Gradle sync, and press Run. From the command line: `./gradlew assembleDebug`
or `./gradlew installDebug` with a device connected.

## Tests

Unit tests live under `app/src/test/` and run on the JVM (no
device/emulator needed): `./gradlew testDebugUnitTest`, or right-click the
`test` source set in Android Studio -> Run Tests. They cover:

- `util/GamificationEngineTest.kt` - the badge-unlock rules engine (pure logic)
- `ui/auth/PasswordValidationTest.kt` - the POE password policy
- `data/remote/FirestoreMappersTest.kt` - Firestore document -> model
  mapping: rating averages, defaults for missing fields, timestamps
- `util/ConversationsTest.kt` - building the Messages list from raw messages
- `ui/services/{ServicesViewModel,ServiceDetailViewModel}Test.kt` and
  `ui/transport/TransportViewModelTest.kt` - the ViewModel layer, including
  the Gamification and Driver/provider ratings wiring described below

Instrumented/UI tests (`app/src/androidTest/`) are scaffolded via the
Espresso + Compose test dependencies in `app/build.gradle.kts` but none are
checked in yet - the fastest place to add device-level coverage next is a
Compose `createAndroidComposeRule` smoke test per screen.

CI (`.github/workflows/ci.yml`) runs `testDebugUnitTest` on every push/PR
using a placeholder `google-services.json` (see the workflow file for why
that's safe) and a standalone Gradle install, so it doesn't depend on the
wrapper jar being present.

## The five custom ("User Defined") features

Selected from the Part 1 design document's "innovative features" list as
the five most implementable within the POE's timeline:

1. **Gamification** - `util/GamificationEngine.kt` (pure rules engine) +
   `UserRepository.awardGamification`, which writes a ledger entry
   (`users/{uid}/awards/{ACTION_sourceId}`) and the matching points, award
   count and badges in one batch - verified by `firestore.rules`, so each
   service, ride or completed booking pays once. Points come from listing a
   service (`ServicesViewModel`), offering a ride (`TransportViewModel`) and
   completed bookings, on both sides (`HistoryViewModel`). Shown on
   `ui/profile/ProfileScreen.kt`.
2. **Record-keeping** - every booking is a Firestore document, surfaced as
   transaction history on `ui/profile/HistoryScreen.kt`
   (`HistoryViewModel` + `BookingRepository`), where providers accept,
   decline and complete requests; accepting a ride booking takes a seat.
3. **Driver/provider ratings** - the booker of a completed booking rates it
   1-5 stars once, from their history (`UserRepository.rateBooking`,
   `ratings/{bookingId}`), stored as a running sum and count.
4. **In-app messaging** - `ui/messages/`: a conversation list plus a live
   chat thread on Firestore snapshot listeners. Messages sent offline show
   as "Sending…" and are delivered on reconnect. Your own messages can be
   edited or deleted (long-press); people can be blocked or reported
   (`SafetyRepository`).
5. **Categorized search/filtering** - `ui/services/ServicesScreen.kt`
   (category chips and text search are both Firestore queries; text search
   is an `array-contains` on each service's `searchTokens`, see
   `util/SearchTokens.kt`).

## Project layout

```
app/src/main/java/com/collective/app/
  data/
    model/          domain models mirroring the Firestore documents
    remote/          Firestore document mappers + helpers, form DTOs
    repository/      one repository per collection; reads/writes Firestore
  di/                Hilt module (Firebase Auth, Firestore with offline persistence)
  ui/
    navigation/      NavGraph, bottom nav, auth-gated start destination
    auth/            Login, Register
    home/            dashboard
    services/        marketplace list/detail/create
    transport/       route/carpool board + Google Map
    messages/        conversation list + chat thread
    profile/         profile, edit profile, settings (language), history
  util/               Resource<T> wrapper, GamificationEngine, NetworkMonitor, Constants
```

## Development Workflow

### Data Flow

The app follows a standard MVVM architecture with Repository pattern:
1. **UI (Compose)**: Observes StateFlow from ViewModels.
2. **ViewModel**: Handles UI logic and communicates with Repositories.
3. **Repository**: Manages data fetching from Firestore and local caching.
4. **Hilt**: Provides dependency injection for Firebase instances and Repositories.

### Adding new features
1. Define the Firestore model in `data/model/`.
2. Create/Update a Repository in `data/repository/`.
3. Implement the business logic in a `ViewModel`.
4. Create the Compose UI in `ui/` and wire it up in `ui/navigation/NavGraph.kt`.

## Multi-language support

`Settings -> Language` switches the whole app between English, Afrikaans,
and Setswana at runtime via `AppCompatDelegate.setApplicationLocales(...)`
(per-app language, no restart required on API 33+, and backed by
`androidx.appcompat` on older versions). Translated strings live in
`res/values-af/strings.xml` and `res/values-tn/strings.xml`. **These
translations were produced with AI assistance and have not been reviewed
by a native Afrikaans or Setswana speaker** - see the POE's AI Usage
Write-up for the disclosure, and treat them as a starting point that should
be checked before final submission.

## Current limitations / Phase 2

This is the Part 2 prototype layer of a two-phase plan (see the root
`README.md`). Biometric re-authentication and push notifications (FCM)
have UI affordances already in place (see `SettingsScreen.kt`) but are
intentionally disabled pending that phase, so the toggles are visible but
non-functional and say so.

Offline mode comes from Firestore's on-device persistence, enabled in
`di/FirebaseModule.kt`:

- **Reads** - every document the app has read is kept on the device, and
  queries are answered from that copy when there's no connection.
- **Writes** - anything changed offline (a new service or ride, a booking,
  a message, a profile edit, a rating, accepting/cancelling a booking) is
  applied to the local copy at once and uploaded by Firestore when
  connectivity returns, including after an app restart. A banner at the
  top of the app says when you're offline, and chat messages still
  uploading are marked "Sending…".

Limits: a screen never opened while online has nothing saved to show
offline, and a queued write the security rules reject on upload is
dropped by Firestore rather than retried.
