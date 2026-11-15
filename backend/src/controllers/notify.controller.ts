import { Response } from "express";
import { getFirestore, getMessaging } from "../config/firebase";
import { AuthenticatedRequest } from "../middleware/auth";
import { ApiError, asyncHandler } from "../middleware/errorHandler";
import { logger } from "../utils/logger";

/**
 * POST /api/notify - real-time push notifications (Firebase Cloud Messaging).
 *
 * The app writes to Firestore directly, then asks this endpoint to tell the
 * other person: { type, id } names the booking, message or review it just
 * wrote. Nothing in the request is trusted - the document is read here and
 * the caller must be the one who wrote it, so a student can only notify the
 * person their own action concerns, and each event is sent once (pushLog).
 *
 * The push is data-only: the app builds the text itself, in the user's
 * language, and checks their notification switches before showing it.
 * Reference: https://firebase.google.com/docs/cloud-messaging/send-message
 */
export const NOTIFY_TYPES = ["booking_request", "booking_update", "message", "review"] as const;
export type NotifyType = (typeof NOTIFY_TYPES)[number];

const ID_PATTERN = /^[A-Za-z0-9_-]{1,128}$/;
const MAX_TEXT = 200;
const MAX_TOKENS = 10;
const DEAD_TOKEN_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
]);

type Data = FirebaseFirestore.DocumentData;
type Db = FirebaseFirestore.Firestore;

interface Push {
  recipient: string;
  dedupeKey: string;
  data: Record<string, string>;
}

function text(value: unknown): string {
  return typeof value === "string" ? value.slice(0, MAX_TEXT) : "";
}

function millis(value: unknown): string {
  if (value && typeof (value as { toMillis?: unknown }).toMillis === "function") {
    return String((value as { toMillis: () => number }).toMillis());
  }
  return typeof value === "number" ? String(value) : "";
}

async function load(db: Db, collection: string, id: string): Promise<Data> {
  const snap = await db.collection(collection).doc(id).get();
  if (!snap.exists) throw new ApiError(404, "Not found");
  return snap.data() as Data;
}

async function displayName(db: Db, uid: string): Promise<string> {
  const snap = await db.collection("users").doc(uid).get();
  const user = (snap.exists ? snap.data() : {}) as Data;
  return [text(user.firstName), text(user.lastName)].filter(Boolean).join(" ");
}

async function listingTitle(db: Db, booking: Data): Promise<string> {
  if (typeof booking.serviceId === "string") {
    const snap = await db.collection("services").doc(booking.serviceId).get();
    return snap.exists ? text((snap.data() as Data).title) : "";
  }
  if (typeof booking.rideId === "string") {
    const snap = await db.collection("rides").doc(booking.rideId).get();
    if (!snap.exists) return "";
    const ride = snap.data() as Data;
    return `${text(ride.pickupLocation)} → ${text(ride.destination)}`;
  }
  return "";
}

/** Checks the caller really did what they're notifying about, and works out who hears about it. */
async function buildPush(db: Db, type: NotifyType, id: string, caller: string): Promise<Push> {
  switch (type) {
    case "booking_request": {
      const booking = await load(db, "bookings", id);
      if (booking.userId !== caller) throw new ApiError(403, "Not your booking");
      if (booking.status !== "Pending" || typeof booking.providerId !== "string") {
        throw new ApiError(409, "Nothing to notify");
      }
      return {
        recipient: booking.providerId,
        dedupeKey: `booking_request_${id}`,
        data: {
          name: await displayName(db, caller),
          title: await listingTitle(db, booking),
          slot: millis(booking.scheduledFor),
        },
      };
    }
    case "booking_update": {
      const booking = await load(db, "bookings", id);
      if (booking.providerId !== caller) throw new ApiError(403, "Not your listing");
      if (!["Accepted", "Declined"].includes(booking.status) || typeof booking.userId !== "string") {
        throw new ApiError(409, "Nothing to notify");
      }
      return {
        recipient: booking.userId,
        dedupeKey: `booking_update_${id}_${booking.status}`,
        data: {
          status: booking.status,
          name: await displayName(db, caller),
          title: await listingTitle(db, booking),
        },
      };
    }
    case "message": {
      const message = await load(db, "messages", id);
      if (message.senderId !== caller) throw new ApiError(403, "Not your message");
      const hiddenFor = Array.isArray(message.hiddenFor) ? message.hiddenFor : [];
      if (typeof message.receiverId !== "string" || hiddenFor.includes(message.receiverId)) {
        throw new ApiError(409, "Nothing to notify");
      }
      return {
        recipient: message.receiverId,
        dedupeKey: `message_${id}`,
        data: { senderId: caller, name: await displayName(db, caller), text: text(message.message) },
      };
    }
    case "review": {
      const review = await load(db, "ratings", id);
      if (review.raterId !== caller) throw new ApiError(403, "Not your review");
      if (typeof review.targetId !== "string") throw new ApiError(409, "Nothing to notify");
      return {
        recipient: review.targetId,
        dedupeKey: `review_${id}`,
        data: {
          stars: String(Number(review.stars) || 0),
          comment: text(review.comment),
          targetName: await displayName(db, review.targetId),
        },
      };
    }
  }
}

function isAlreadyExists(err: unknown): boolean {
  const code = (err as { code?: unknown }).code;
  return code === 6 || code === "already-exists";
}

export const notify = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const { type, id } = (req.body ?? {}) as { type?: unknown; id?: unknown };
  if (typeof type !== "string" || !(NOTIFY_TYPES as readonly string[]).includes(type)) {
    throw new ApiError(400, `type must be one of ${NOTIFY_TYPES.join(", ")}`);
  }
  if (typeof id !== "string" || !ID_PATTERN.test(id)) {
    throw new ApiError(400, "id must be a document id");
  }

  const caller = req.uid as string;
  const db = getFirestore();
  const push = await buildPush(db, type as NotifyType, id, caller);

  const recipientRef = db.collection("users").doc(push.recipient);
  const recipientSnap = await recipientRef.get();
  const recipient = (recipientSnap.exists ? recipientSnap.data() : {}) as Data;
  const allTokens: string[] = Array.isArray(recipient.fcmTokens)
    ? recipient.fcmTokens.filter((t: unknown): t is string => typeof t === "string" && t.length > 0)
    : [];
  const tokens = allTokens.slice(-MAX_TOKENS);
  if (recipient.deleted === true || tokens.length === 0) {
    res.status(200).json({ sent: 0, reason: "no devices" });
    return;
  }

  // One push per event, however often the app retries.
  const logRef = db.collection("pushLog").doc(push.dedupeKey);
  try {
    await logRef.create({ type, id, by: caller, to: push.recipient, at: new Date() });
  } catch (err) {
    if (isAlreadyExists(err)) {
      res.status(200).json({ sent: 0, reason: "already sent" });
      return;
    }
    throw err;
  }

  let result;
  try {
    result = await getMessaging().sendEachForMulticast({
      tokens,
      data: { ...push.data, type, id, recipient: push.recipient },
      android: { priority: "high" },
    });
  } catch (err) {
    // Let the app's retry try again.
    await logRef.delete();
    throw err;
  }

  const dead = new Set(
    tokens.filter((_, i) => {
      const response = result.responses[i];
      return !response.success && DEAD_TOKEN_CODES.has(response.error?.code ?? "");
    })
  );
  if (dead.size > 0) {
    await recipientRef.update({ fcmTokens: allTokens.filter((t) => !dead.has(t)) });
    logger.info("Removed expired push tokens", { count: dead.size });
  }

  logger.info("Push sent", { type, sent: result.successCount, failed: result.failureCount });
  res.status(200).json({ sent: result.successCount });
});
