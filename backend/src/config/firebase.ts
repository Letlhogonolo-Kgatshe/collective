import * as admin from "firebase-admin";

/**
 * Initialises the Firebase Admin SDK exactly once.
 *
 * Locally / in CI this reads the service account key referenced by
 * GOOGLE_APPLICATION_CREDENTIALS (see .env.example). In production
 * (Render/Railway/Azure) the same env var can instead point at a
 * mounted secret file, or FIREBASE_SERVICE_ACCOUNT_JSON can hold the
 * raw JSON string, which is useful when the host does not support
 * mounting files.
 */
function buildCredential(): admin.credential.Credential {
  const rawJson = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;

  if (rawJson) {
    const parsed = JSON.parse(rawJson);
    return admin.credential.cert(parsed);
  }

  // Falls back to GOOGLE_APPLICATION_CREDENTIALS file path, or
  // Application Default Credentials when running on GCP infra.
  return admin.credential.applicationDefault();
}

let app: admin.app.App;

export function getFirebaseApp(): admin.app.App {
  if (!app) {
    app = admin.apps.length
      ? (admin.apps[0] as admin.app.App)
      : admin.initializeApp({
          credential: buildCredential(),
          projectId: process.env.FIREBASE_PROJECT_ID,
        });
  }
  return app;
}

export function getFirestore(): admin.firestore.Firestore {
  return getFirebaseApp().firestore();
}

export function getAuth(): admin.auth.Auth {
  return getFirebaseApp().auth();
}

export function getMessaging(): admin.messaging.Messaging {
  return getFirebaseApp().messaging();
}
