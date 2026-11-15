# Collective API

> **What this API does today.** The Android app reads and writes Firebase
> Auth and Firestore directly (the access rules live in `../firestore.rules`).
> Deployed, this API does one job: it sends the app's **push notifications**
> through Firebase Cloud Messaging (`POST /api/notify`). It also holds the seed
> script (`npm run seed`). The Part 1 REST endpoints below are kept as a
> reference, but are only served with `ENABLE_LEGACY_ROUTES=true`: they use the
> Admin SDK, which bypasses the security rules, so they stay off in production.

Custom REST API for the **Collective** student app, backed by Firebase
Firestore and Firebase Authentication through the Firebase Admin SDK.

Every request other than `/health` needs a valid Firebase ID token in the
`Authorization: Bearer <idToken>` header, which the Android app gets from the
Firebase Auth SDK after sign-in; tokens of signed-out or disabled accounts are
refused. Bodies over 16 KB are refused, and server errors never return
internal details.

## Tech stack

- Node.js 18+, Express, TypeScript
- Firebase Admin SDK (Auth verification + Firestore)
- Jest + Supertest for unit/integration tests (Firestore/Auth are faked in
  tests - see `tests/mocks/firebaseMock.ts` - so the suite runs fully
  offline in CI with no real Firebase project needed)

## Project layout

```
backend/
  src/
    config/firebase.ts       Firebase Admin SDK initialisation
    middleware/               auth (ID token verification), validation, error handling
    controllers/               one per resource (auth, users, services, rides, bookings, messages)
    routes/                    Express routers mapping to controllers
    models/types.ts            TypeScript interfaces mirroring the Firestore schema
    app.ts                     builds the Express app (used directly by tests)
    index.ts                   starts the HTTP server
  tests/                       Jest + Supertest tests, with a fake Firestore/Auth
```

## Endpoints

| Method | Endpoint             | Auth | Description                              |
|--------|-----------------------|------|-------------------------------------------|
| GET    | /health               | No   | Liveness check                            |
| POST   | /api/notify           | Yes  | Push-notify the other person about a booking, answer, message or review the caller just wrote (`{ type, id }`); checks the caller wrote it, sends once, rate-limited |

Part 1 endpoints - only with `ENABLE_LEGACY_ROUTES=true`:

| Method | Endpoint             | Auth | Description                              |
|--------|-----------------------|------|-------------------------------------------|
| POST   | /api/auth/register    | Yes  | Create the Firestore profile for the signed-in user |
| POST   | /api/auth/login       | Yes  | Fetch the signed-in user's profile        |
| POST   | /api/auth/logout      | Yes  | Revoke refresh tokens                     |
| GET    | /api/users            | Yes  | List users                                |
| GET    | /api/users/:id        | Yes  | Get a user profile                        |
| PUT    | /api/users/:id        | Yes  | Update own profile                        |
| GET    | /api/services         | Yes  | List/search/filter services (`?category=&search=`) |
| GET    | /api/services/:id     | Yes  | Service details                           |
| POST   | /api/services         | Yes  | Create a service                          |
| PUT    | /api/services/:id     | Yes  | Update own service                        |
| DELETE | /api/services/:id     | Yes  | Delete own service                        |
| GET    | /api/rides            | Yes  | List rides (`?carpool=true`)              |
| GET    | /api/rides/:id        | Yes  | Ride details                              |
| POST   | /api/rides            | Yes  | Offer a ride                              |
| PUT    | /api/rides/:id        | Yes  | Update own ride                           |
| DELETE | /api/rides/:id        | Yes  | Delete own ride                           |
| POST   | /api/bookings         | Yes  | Book a service or reserve a ride seat (triggers FCM push to the owner) |
| GET    | /api/bookings         | Yes  | List own bookings                         |
| PUT    | /api/bookings/:id     | Yes  | Update booking status                     |
| GET    | /api/messages/conversations | Yes | One row per person you've messaged, most recent first |
| GET    | /api/messages?with=id | Yes  | Conversation thread with one user         |
| POST   | /api/messages         | Yes  | Send a message (triggers FCM push to the receiver) |

## Local setup

1. `npm install`
2. Copy `.env.example` to `.env` and fill in `FIREBASE_PROJECT_ID`.
3. Download a service account key from **Firebase console -> Project
   settings -> Service accounts -> Generate new private key**, save it as
   `backend/serviceAccountKey.json` (already gitignored), and point
   `GOOGLE_APPLICATION_CREDENTIALS` at it in `.env`.
4. `npm run dev` starts the API on `http://localhost:3000` with hot reload.
5. `npm test` runs the Jest suite (no real Firebase project required - it
   uses an in-memory fake).

## Deployment

`render.yaml` is a ready-to-use Render Blueprint (free tier). Railway,
Azure App Service, or Fly.io work the same way: build with `npm ci && npm
run build`, start with `npm start`, and set `FIREBASE_PROJECT_ID` +
`FIREBASE_SERVICE_ACCOUNT_JSON` (the full service account JSON as one
environment variable) as secrets. GitHub Student Developer Pack credits
cover Azure/DigitalOcean if you'd rather host there.

Once deployed, put the live base URL (e.g.
`https://collective-api.onrender.com/`) into `android/local.properties` as
`COLLECTIVE_API_URL`, and the app starts sending push notifications. The
sample data is never seeded on startup unless `SEED_ON_STARTUP=true` - the
sample accounts share a published password.

## Testing & CI

`npm run test:ci` runs the full suite with coverage in non-interactive
mode - this is what `.github/workflows/ci.yml` runs on every push/PR.
