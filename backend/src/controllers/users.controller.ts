import { Response } from "express";
import * as admin from "firebase-admin";
import { getFirestore } from "../config/firebase";
import { AuthenticatedRequest } from "../middleware/auth";
import { asyncHandler } from "../middleware/errorHandler";
import { ApiError } from "../middleware/errorHandler";

const USERS_COLLECTION = "users";

/** GET /api/users - list users (used for driver/tutor discovery, ratings, leaderboards). */
export const getUsers = asyncHandler(async (_req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const snapshot = await db.collection(USERS_COLLECTION).limit(100).get();
  const users = snapshot.docs.map((doc) => doc.data());
  res.status(200).json({ users });
});

/** GET /api/users/:id - retrieve a single user profile. */
export const getUserById = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const snapshot = await db.collection(USERS_COLLECTION).doc(req.params.id).get();

  if (!snapshot.exists) {
    throw new ApiError(404, `User ${req.params.id} not found`);
  }

  res.status(200).json({ user: snapshot.data() });
});

/** PUT /api/users/:id - update profile fields (own profile only). */
export const updateUser = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  if (req.uid !== req.params.id) {
    throw new ApiError(403, "You may only update your own profile");
  }

  const db = getFirestore();
  const userRef = db.collection(USERS_COLLECTION).doc(req.params.id);
  const snapshot = await userRef.get();
  if (!snapshot.exists) {
    throw new ApiError(404, `User ${req.params.id} not found`);
  }

  const allowedFields = [
    "firstName",
    "lastName",
    "university",
    "phoneNumber",
    "skills",
    "transportRole",
    "fcmTokens",
  ];
  const updates: Record<string, unknown> = {};
  for (const field of allowedFields) {
    if (req.body[field] !== undefined) {
      updates[field] = req.body[field];
    }
  }
  updates.updatedAt = admin.firestore.FieldValue.serverTimestamp();

  await userRef.update(updates);
  const updated = await userRef.get();
  res.status(200).json({ user: updated.data() });
});

/**
 * POST /api/users/:id/award - custom feature: Gamification. Called by the
 * client after an action worth points (booking made, service created,
 * ride offered, transaction completed - see util/GamificationEngine.kt).
 * Restricted to awarding your own account to prevent one user inflating
 * another's stats. Runs inside a Firestore transaction (read-modify-write)
 * so concurrent awards from rapid actions can't silently clobber each
 * other's points/badges.
 */
export const awardGamification = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  if (req.uid !== req.params.id) {
    throw new ApiError(403, "You may only award points/badges to your own account");
  }

  const { pointsDelta, badge } = req.body as { pointsDelta?: number; badge?: string };
  if (pointsDelta === undefined && !badge) {
    throw new ApiError(400, "Provide pointsDelta and/or badge");
  }

  const db = getFirestore();
  const userRef = db.collection(USERS_COLLECTION).doc(req.params.id);

  const updatedUser = await db.runTransaction(async (transaction) => {
    const snapshot = await transaction.get(userRef);
    if (!snapshot.exists) {
      throw new ApiError(404, `User ${req.params.id} not found`);
    }

    const data = snapshot.data() as Record<string, unknown>;
    const currentPoints = typeof data.points === "number" ? data.points : 0;
    const currentBadges = Array.isArray(data.badges) ? (data.badges as string[]) : [];

    const newPoints = typeof pointsDelta === "number" ? currentPoints + pointsDelta : currentPoints;
    const newBadges = badge && !currentBadges.includes(badge) ? [...currentBadges, badge] : currentBadges;

    transaction.update(userRef, {
      points: newPoints,
      badges: newBadges,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    return { ...data, points: newPoints, badges: newBadges };
  });

  res.status(200).json({ user: updatedUser });
});

/**
 * POST /api/users/:id/rate - custom feature: Driver/provider ratings.
 * Recomputes a running average using ratingCount so the stored `rating`
 * stays an accurate mean without needing to store every individual rating
 * document. A user cannot rate themselves.
 */
export const rateUser = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  if (req.uid === req.params.id) {
    throw new ApiError(400, "You cannot rate yourself");
  }

  const { rating } = req.body as { rating?: number };
  if (typeof rating !== "number" || rating < 1 || rating > 5) {
    throw new ApiError(400, "rating must be a number between 1 and 5");
  }

  const db = getFirestore();
  const userRef = db.collection(USERS_COLLECTION).doc(req.params.id);

  const updatedUser = await db.runTransaction(async (transaction) => {
    const snapshot = await transaction.get(userRef);
    if (!snapshot.exists) {
      throw new ApiError(404, `User ${req.params.id} not found`);
    }

    const data = snapshot.data() as Record<string, unknown>;
    const currentRating = typeof data.rating === "number" ? data.rating : 0;
    const currentCount = typeof data.ratingCount === "number" ? data.ratingCount : 0;

    const newCount = currentCount + 1;
    const newRating = (currentRating * currentCount + rating) / newCount;

    transaction.update(userRef, {
      rating: newRating,
      ratingCount: newCount,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    return { ...data, rating: newRating, ratingCount: newCount };
  });

  res.status(200).json({ user: updatedUser });
});
