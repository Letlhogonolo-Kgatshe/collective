import { Response } from "express";
import * as admin from "firebase-admin";
import { getAuth, getFirestore } from "../config/firebase";
import { AuthenticatedRequest } from "../middleware/auth";
import { asyncHandler } from "../middleware/errorHandler";
import { UserProfile } from "../models/types";

const USERS_COLLECTION = "users";

/**
 * POST /api/auth/register
 *
 * The Android client creates the actual Firebase Auth account itself
 * (email/password or Google SSO) and then calls this endpoint - with the
 * resulting ID token attached - to create the matching Firestore user
 * profile document. Keeping account creation client-side and profile
 * creation server-side is the standard split between Firebase Auth and a
 * custom REST API layer.
 */
export const register = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const uid = req.uid as string;
  const { firstName, lastName, university, phoneNumber } = req.body;

  const db = getFirestore();
  const userRef = db.collection(USERS_COLLECTION).doc(uid);
  const existing = await userRef.get();

  if (existing.exists) {
    res.status(200).json({ message: "User already registered", user: existing.data() });
    return;
  }

  const now = admin.firestore.FieldValue.serverTimestamp();
  const newUser: UserProfile = {
    userId: uid,
    firstName: firstName ?? "",
    lastName: lastName ?? "",
    university: university ?? "",
    email: req.userEmail ?? "",
    phoneNumber: phoneNumber ?? "",
    rating: 0,
    ratingCount: 0,
    points: 0,
    badges: [],
    transportRole: "passenger",
    skills: [],
    fcmTokens: [],
    createdAt: now,
    updatedAt: now,
  };

  await userRef.set(newUser);
  res.status(201).json({ message: "User registered", user: newUser });
});

/**
 * POST /api/auth/login
 *
 * Login itself happens client-side against Firebase Auth. This endpoint
 * simply confirms the presented ID token is valid and returns the
 * matching Firestore profile, giving the app a single call to fetch
 * "who am I" right after sign-in.
 */
export const login = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const uid = req.uid as string;
  const db = getFirestore();
  const snapshot = await db.collection(USERS_COLLECTION).doc(uid).get();

  if (!snapshot.exists) {
    res.status(404).json({ error: "No profile found for this account. Call /api/auth/register first." });
    return;
  }

  res.status(200).json({ user: snapshot.data() });
});

/**
 * POST /api/auth/logout
 *
 * Revokes all refresh tokens for the user, forcing re-authentication on
 * every other signed-in device/session. The Android client should also
 * call FirebaseAuth.signOut() locally.
 */
export const logout = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const uid = req.uid as string;
  await getAuth().revokeRefreshTokens(uid);
  res.status(200).json({ message: "Logged out and refresh tokens revoked" });
});
