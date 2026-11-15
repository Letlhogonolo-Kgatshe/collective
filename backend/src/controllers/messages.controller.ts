import { Response } from "express";
import * as admin from "firebase-admin";
import { getFirestore, getMessaging } from "../config/firebase";
import { AuthenticatedRequest } from "../middleware/auth";
import { asyncHandler, ApiError } from "../middleware/errorHandler";

const MESSAGES_COLLECTION = "messages";
const USERS_COLLECTION = "users";

/** GET /api/messages?with=<otherUserId> - conversation thread with one user. */
export const getMessages = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const { with: otherUserId } = req.query as { with?: string };
  if (!otherUserId) {
    throw new ApiError(400, "Query param 'with' (the other user's id) is required");
  }

  const db = getFirestore();
  const [sentSnap, receivedSnap] = await Promise.all([
    db.collection(MESSAGES_COLLECTION).where("senderId", "==", req.uid).where("receiverId", "==", otherUserId).limit(200).get(),
    db.collection(MESSAGES_COLLECTION).where("senderId", "==", otherUserId).where("receiverId", "==", req.uid).limit(200).get(),
  ]);

  const messages = [...sentSnap.docs, ...receivedSnap.docs]
    .map((doc) => doc.data())
    .sort((a, b) => (a.timestamp?.toMillis?.() ?? 0) - (b.timestamp?.toMillis?.() ?? 0));

  res.status(200).json({ messages });
});

/**
 * GET /api/messages/conversations - one row per person the current user
 * has exchanged messages with, each carrying the most recent message.
 * Powers the Messages list screen (design doc Screen 4).
 */
export const getConversations = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();

  const [sentSnap, receivedSnap] = await Promise.all([
    db.collection(MESSAGES_COLLECTION).where("senderId", "==", req.uid).limit(500).get(),
    db.collection(MESSAGES_COLLECTION).where("receiverId", "==", req.uid).limit(500).get(),
  ]);

  const allMessages = [...sentSnap.docs, ...receivedSnap.docs].map((doc) => doc.data());

  const latestByOtherUser = new Map<string, FirebaseFirestore.DocumentData>();
  for (const message of allMessages) {
    const otherUserId = message.senderId === req.uid ? message.receiverId : message.senderId;
    const existing = latestByOtherUser.get(otherUserId);
    const existingMillis = existing?.timestamp?.toMillis?.() ?? 0;
    const currentMillis = message.timestamp?.toMillis?.() ?? 0;
    if (!existing || currentMillis >= existingMillis) {
      latestByOtherUser.set(otherUserId, message);
    }
  }

  const conversations = Array.from(latestByOtherUser.entries())
    .map(([otherUserId, message]) => ({
      otherUserId,
      lastMessage: message.message,
      lastMessageTimestamp: message.timestamp,
      unread: message.receiverId === req.uid && message.read === false,
    }))
    .sort((a, b) => (b.lastMessageTimestamp?.toMillis?.() ?? 0) - (a.lastMessageTimestamp?.toMillis?.() ?? 0));

  res.status(200).json({ conversations });
});

/** POST /api/messages - send a message, and push-notify the receiver. */
export const sendMessage = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const { receiverId, message } = req.body;

  const db = getFirestore();
  const ref = db.collection(MESSAGES_COLLECTION).doc();
  // A concrete Timestamp rather than a serverTimestamp() sentinel: the
  // sentinel serialises to `{}` in this response, which the client can't
  // parse into a timestamp. The API server is the only writer here, so its
  // clock is authoritative enough.
  const doc = {
    messageId: ref.id,
    senderId: req.uid,
    receiverId,
    message,
    timestamp: admin.firestore.Timestamp.now(),
    read: false,
  };

  await ref.set(doc);

  try {
    const receiverSnap = await db.collection(USERS_COLLECTION).doc(receiverId).get();
    const tokens: string[] = receiverSnap.data()?.fcmTokens ?? [];
    if (tokens.length > 0) {
      await getMessaging().sendEachForMulticast({
        tokens,
        notification: { title: "New message on Collective", body: message },
        data: { senderId: req.uid as string },
      });
    }
  } catch (notifyErr) {
    // eslint-disable-next-line no-console
    console.warn("Push notification failed", notifyErr);
  }

  res.status(201).json({ message: doc });
});
