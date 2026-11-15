# Google Play store listing — Collective

Everything needed to fill in **Play Console → Grow → Store presence → Main store listing** and the app content forms. Character limits are Google Play's.

## App details

**App name** (max 30): `Collective: Student Marketplace`

**Short description** (max 80):
`Book student services, share lifts and chat - made for Cape Town campuses.`

**Full description** (max 4000):

```
Collective brings your campus together. Find a tutor, sell your skills, share a lift home and chat - all with students you can trust.

SERVICES MARKETPLACE
• Browse tutoring, tech help, design, errands and more from fellow students
• Search by subject, category or name
• Book like an appointment: pick a day and time, add a note, review and confirm
• Offer your own services and edit them any time

LIFTS AND CARPOOLS
• See rides on a full-screen map with the real road route, distance and driving time
• Book a seat on a one-off trip, or join a regular weekday carpool
• Only drivers verified in person can offer rides - look for the badge and their car
• Departure reminders before every trip, even when the app is closed
• Share trip and SOS: send your route to someone you trust, or call 112 / SAPS in one tap

MESSAGES
• Chat with providers, drivers and passengers in real time
• Read ticks, unread counts, edit or delete messages
• Block or report anyone who makes you uncomfortable

RATINGS AND REWARDS
• Rate providers and drivers after a completed booking
• Earn points and badges for listing services, offering rides and completing bookings

BUILT FOR YOU
• Sign in with Google, email, or your fingerprint
• English, Afrikaans and Setswana
• Light and dark themes
• Works offline - your changes sync when you reconnect
• Delete your account any time, right from Settings

Collective is a student project made for Cape Town campuses including UCT, CPUT, Stellenbosch, UWC and IIE Varsity College.
```

**App category:** Social (alternative: Lifestyle)
**Tags:** Education, Carpooling, Marketplace
**Contact email:** Tlhogikgatshe@gmail.com
**Privacy policy URL:** https://github.com/Letlhogonolo-Kgatshe/collective/blob/main/docs/privacy-policy.md

## Graphics to prepare

| Asset | Size | Notes |
|---|---|---|
| App icon | 512 × 512 PNG, 32-bit, max 1 MB | Export from `android/app/src/main/ic_launcher-playstore.png` |
| Feature graphic | 1024 × 500 PNG or JPG | Brand violet background, the hands logo and "Collective - your campus, together" |
| Phone screenshots | 2-8, 16:9 or 9:16, 320-3840 px per side | Use `01`–`08` in [`screenshots/`](screenshots/README.md) |

## App content forms

**Privacy policy:** publish `docs/privacy-policy.md`, for example with GitHub Pages (Settings → Pages → deploy from the `main` branch, `/docs` folder). The policy is then at `https://<user>.github.io/<repo>/privacy-policy`. A private repository needs GitHub Pages on a paid plan, or you can paste the policy into a Google Doc shared publicly.

**Data safety** (answers that match the app):
- Data is encrypted in transit: **Yes** (HTTPS only)
- Users can request deletion: **Yes** (Settings → Delete account)
- Collected and shared:

| Data type | Collected | Shared with third parties | Purpose | Optional? |
|---|---|---|---|---|
| Name | Yes | No | App functionality, account management | Required |
| Email address | Yes | No | Account management | Required |
| Phone number | Yes | No | App functionality | Optional |
| Approximate/precise location | No (stays on the device) | - | - | - |
| Messages (in-app) | Yes | No | App functionality | Optional |
| Other user-generated content (listings, reviews) | Yes | No | App functionality | Optional |
| Device or other IDs (push token) | Yes | No | App functionality (notifications) | Required |

Firebase acts as a service provider (processing on our behalf), which Google Play does not count as "sharing".

**Content rating questionnaire:** a social/communication app where users can talk to each other and share their location by choice → expect a rating of about PEGI 12 / Teen. Answer "Yes" to user interaction (chat) and "Yes" to sharing location only through the user's own action.

**Target audience:** 18 and over.
**Ads:** No ads.
**Account deletion:** in the app (Settings → Delete account); also give the privacy policy link as the web deletion route.
**Government apps / financial features / health:** No.

## Release

- Upload the **signed release** (`./gradlew bundleRelease` gives the `.aab` Play wants; `assembleRelease` gives the APK for the POE submission).
- Version: **1.0.0** (versionCode 2).
- Release notes for Play (max 500): `First release: book student services, share lifts on a live map, chat, and earn points - in English, Afrikaans and Setswana.`
