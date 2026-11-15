# Collective — Release notes

## 1.0.0 — Final POE (October 2026)

Everything below was added or changed after the Part 2 prototype (submitted 22 September 2026, `03483cc`). Features marked **★ Innovative** are Collective's own ideas, beyond the brief's minimum requirements.

### Lecturer feedback on Part 2

Each point from the Part 2 marking rubric, and the change that answers it.

| Rubric item | Feedback | What changed | Where |
|---|---|---|---|
| SSO sign-in | Google sign-in uses the deprecated GoogleSignIn API, and there is no forgot password option. | Google sign-in moved to **Credential Manager**. The Login screen has **Forgot password?**, which sends a reset email. | `ui/auth/GoogleCredentialSignIn.kt`, `data/repository/AuthRepository.kt` |
| Settings menu | Language is the only setting that can be changed, and profile editing sits on a separate screen. | Settings now groups Account (including **Edit profile**), Appearance, Transport, Safety and Notifications in one place. | `ui/profile/SettingsScreen.kt` |
| REST API | The rules limit each write but not how often, so a user can keep adding up to 25 points to their own profile and rate the same person any number of times. | Points need a ledger entry, `users/{uid}/awards/{action_sourceId}`, tied to a real service, ride or completed booking, so each can only pay out once. Ratings are limited to one per completed booking, `ratings/{bookingId}`. | `firestore.rules` |
| REST API integration | Service text search only filters the listings already downloaded to the phone instead of querying Firestore. | Search now queries Firestore with `array-contains` on each service's `searchTokens`. | `data/repository/ServiceRepository.kt`, `util/SearchTokens.kt` |
| User defined 1 | Booking a ride never reduces the available seats, so a full ride can keep being booked, and the booker can mark their own booking as Completed. | Accepting a ride booking takes a seat in a transaction, cancelling gives it back, and full rides refuse new bookings. The rules only let the provider or driver move a booking along, and only Pending → Accepted/Declined → Completed. | `data/repository/BookingRepository.kt`, `firestore.rules` |
| User defined 2 | Ratings are not tied to a completed booking, so anyone can rate a provider from the service page as often as they like, and points and badges are awarded from the client. | Rating moved from the service page to History: only the booker can rate, once, after the booking is completed. Point and rating writes still come from the app, because Cloud Functions need Firebase's paid plan, but the rules reject any write without a matching ledger or rating document. | `ui/profile/HistoryScreen.kt`, `data/repository/UserRepository.kt`, `firestore.rules` |
| User defined 3 | Messages can never be edited or deleted, and there is no way to block or report another user. | Edit your latest message, delete for me or for everyone, and block or report from the chat. The rules refuse messages between people who have blocked each other, and the admin reviews reports. | `data/repository/MessageRepository.kt`, `data/repository/SafetyRepository.kt` |
| User interface | Clean and consistent, but mostly default Material 3 styling with little visual identity. | A brand palette, colour-coded category tiles and status pills, the hands logo and animation, a planner-style Home, WhatsApp-style chat and appointment-style booking. It still uses the Material 3 components and the default font. | `ui/theme/`, `ui/home/HomeScreen.kt` |

### Required final-POE features

| Feature | What was added | Where |
|---|---|---|
| **Biometric authentication** | **Sign in with fingerprint or face** adds a third button to the Login screen. For an email account the password is stored encrypted with an Android Keystore key that only unlocks after a strong biometric check, and is destroyed when new fingerprints or a face are enrolled; a Google account signs straight back in. Optional **app lock** asks for the fingerprint on launch and after a minute away. | `security/BiometricCredentialStore.kt`, `security/AppLock.kt`, `ui/auth/LoginScreen.kt` |
| **Real-time notifications** | Booking requests, accepted/declined answers, new messages and new reviews raise a notification while the app is running. Each kind has its own switch in Settings and its own Android notification channel; tapping one opens the matching screen. **Firebase Cloud Messaging** for alerts when the app is fully closed (the backend's new `POST /api/notify`) is built and tested, but inactive in this release because the backend isn't deployed. | `notifications/`, `backend/src/controllers/notify.controller.ts` |
| **Offline mode with sync** | Firestore's on-device persistence serves saved data and queues every write made offline, uploading it on reconnect. An app-wide banner shows when the phone is offline, and messages still uploading show "Sending…". | `di/FirebaseModule.kt` |
| **Multi-language support** | English, **Afrikaans** and **Setswana** across every new screen, error message and notification, switchable at runtime from Settings. | `res/values-af/`, `res/values-tn/` |
| **Production assets** | Custom adaptive launcher icon, the clasping-hands logo, a system splash on every launch and a one-time hands animation. | `res/mipmap-*`, `res/drawable/`, `ui/components/HandsAnimation.kt` |

### New features

**Account and safety**
- **Google sign-in through Credential Manager** (replacing the deprecated Google Sign-In API), plus **Forgot password?**.
- **South African cellphone validation** against network prefixes (Vodacom, MTN, Cell C, Telkom).
- **★ Innovative — Verified drivers.** Drivers enter their car and licence expiry; the admin checks the documents in person and approves them in the app. Only verified drivers can offer rides, the badge lapses with the licence, and the admin can **revoke** it. No documents are uploaded.
- **★ Innovative — Trip safety.** On an accepted ride, **Share trip** sends the route, time, names and location through WhatsApp/SMS, and on the day an **SOS** sheet offers 112, SAPS (10111) and a ready-written text to the user's emergency contact.
- **Delete account** (a Google Play requirement and a right under POPIA): removes listings, bookings, sent messages and the block list, and leaves an anonymous record so ratings and points can't be reset by re-registering.
- **Block and report** people, and report individual messages; the admin reviews reports.

**Services and bookings**
- **★ Innovative — Appointment-style booking.** A provider page with rating, reviews and availability, a date strip and time slots, a review-and-confirm step and a confirmation. Providers can't accept two slots within an hour of each other.
- **Edit a service** after creating it.
- **Indexed search**: one Firestore query finds services by title fragment, category or provider name, ranked with title matches first.
- **Written reviews** (up to 300 characters) on completed bookings, shown on service pages and a Reviews screen.

**Transport**
- **★ Innovative — Uber-style map.** Full-screen map with the rides in a draggable bottom sheet, the **real road route** with distance and driving time (OSRM), and Western Cape address suggestions.
- **Route vs Carpool**: one-off trips on a set date, or regular commutes on set weekdays.
- **★ Innovative — Departure reminders** 30 min, 1 h or 2 h before an accepted ride or booked slot, fired by WorkManager even when the app is closed; drivers are also told when their ride is full.

**Messages**
- **WhatsApp-style chats**: All/Unread filters, unread counts, sent/read ticks, date chips, grouped bubbles and a pill composer.
- **Edit** your latest message, **delete for everyone** or **delete for me**.

**Profile and home**
- **Planner-style Home**: the next thing you've signed up for, a week strip and blocks for bookings waiting on you.
- **Transaction history** with **Active** and **Past** tabs, status filters with counts, and newest/oldest sorting.
- **★ Innovative — Verifiable gamification.** Points are paid through a one-per-source award ledger that the security rules check, so they can't be farmed by repeating a write; badges are judged on the verified counts.
- **One Settings menu** grouping account, appearance, transport, safety and notifications, with Sign out and Delete account in red at the bottom.
- **First-run introduction**: three swipeable screens, replayable from Settings.

### Design and usability
- A solid-colour visual identity: brand violet, amber and mint accents, colour-coded category tiles and status pills.
- **Design audit** against the [Impeccable](https://github.com/pbakaus/impeccable) checklist:
  - accent colours that meet WCAG AA contrast in light and dark themes;
  - friendly, translated error messages instead of raw database text;
  - loading skeletons, and empty states that say what to do next;
  - Back steps out of multi-step screens;
  - a navigation rail and side panel on tablets and in landscape;
  - larger touch targets.

### Under the hood
- **Firestore security rules** carry the business logic: verified-driver rides, admin-only verification, one rating per completed booking, seats taken and returned with bookings, and messages refused between people who have blocked each other.
- **Backend:** new `POST /api/notify` (checks the caller wrote the event, sends once, rate-limited). Safer defaults: no seeding on startup, signed-out tokens refused, no internal details in errors. The Part 1 endpoints are off unless `ENABLE_LEGACY_ROUTES=true`.
- **Seed data** worked out from a plan (ratings from reviews, points from the award ledger, seats from bookings) so it is always consistent; `npm run backfill` upgrades older data.
- **Logging** with `android.util.Log` across lifecycle, authentication, data and notifications.
- **Release build:** version 1.0.0, release signing read from `local.properties` (the keystore never enters git), R8 shrinking.
- **CI** now builds and tests every push on any branch.
- **Tests:** 126 Android unit tests and 111 backend tests (up from the prototype's suites).

### Known limitations
See [README → Roadmap and known limitations](README.md#roadmap-final-poe-and-known-limitations).

## 0.1.0 — Part 2 prototype (September 2026)

The prototype: Firebase sign-in (email and Google), the services marketplace, transport board with map and location search, live messaging, profile with points and history, the admin user directory, Settings (theme, language), English/Afrikaans/Setswana strings, logging, Firestore offline persistence, unit tests and GitHub Actions.
