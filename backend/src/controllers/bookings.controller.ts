import { Response } from "express";
import * as admin from "firebase-admin";
import { getFirestore, getMessaging } from "../config/firebase";
import { AuthenticatedRequest } from "../middleware/auth";
import { asyncHandler, ApiError } from "../middleware/errorHandler";

const BOOKINGS_COLLECTION = "bookings";
const SERVICES_COLLECTION = "services";
const RIDES_COLLECTION = "rides";
const USERS_COLLECTION = "users";

/** POST /api/bookings - book a service or reserve a ride seat. */
export const createBooking = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const { serviceId, rideId, price } = req.body;

  if (!serviceId && !rideId) {
    throw new ApiError(400, "Provide either serviceId or rideId");
  }

  const db = getFirestore();
  const ref = db.collection(BOOKINGS_COLLECTION).doc();
  const now = admin.firestore.FieldValue.serverTimestamp();

  const booking = {
    bookingId: ref.id,
    userId: req.uid,
    serviceId: serviceId ?? null,
    rideId: rideId ?? null,
    status: "Pending",
    price: Number(price) || 0,
    createdAt: now,
    updatedAt: now,
  };

  await ref.set(booking);

  // Real-time notification (Firebase Cloud Messaging): tell the provider/driver
  // a new booking is waiting on them.
  try {
    const ownerCollection = serviceId ? SERVICES_COLLECTION : RIDES_COLLECTION;
    const ownerId = serviceId ? "userId" : "driverId";
    const targetId = serviceId ?? rideId;
    const ownerSnap = await db.collection(ownerCollection).doc(targetId).get();
    const ownerUid = ownerSnap.data()?.[ownerId];

    if (ownerUid) {
      const ownerUser = await db.collection(USERS_COLLECTION).doc(ownerUid).get();
      const tokens: string[] = ownerUser.data()?.fcmTokens ?? [];
      if (tokens.length > 0) {
        await getMessaging().sendEachForMulticast({
          tokens,
          notification: {
            title: "New booking on Collective",
            body: serviceId ? "Someone booked your service." : "Someone reserved a seat on your ride.",
          },
          data: { bookingId: ref.id },
        });
      }
    }
  } catch (notifyErr) {
    // Notification failures should never fail the booking itself.
    // eslint-disable-next-line no-console
    console.warn("Push notification failed", notifyErr);
  }

  res.status(201).json({ booking });
});

/** GET /api/bookings - list bookings made by the current user. */
export const getBookings = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const snapshot = await db
    .collection(BOOKINGS_COLLECTION)
    .where("userId", "==", req.uid)
    .limit(100)
    .get();
  res.status(200).json({ bookings: snapshot.docs.map((doc) => doc.data()) });
});

/**
 * Resolves the uid that owns whatever a booking points at - the service's
 * provider, or the ride's driver. Returns undefined when the target is gone.
 */
async function findBookingOwnerUid(
  db: FirebaseFirestore.Firestore,
  booking: FirebaseFirestore.DocumentData
): Promise<string | undefined> {
  if (booking.serviceId) {
    const snap = await db.collection(SERVICES_COLLECTION).doc(booking.serviceId).get();
    return snap.data()?.userId;
  }
  if (booking.rideId) {
    const snap = await db.collection(RIDES_COLLECTION).doc(booking.rideId).get();
    return snap.data()?.driverId;
  }
  return undefined;
}

/**
 * GET /api/bookings/incoming - bookings other students have made against the
 * current user's own services and rides, i.e. the ones they need to accept or
 * decline. Ids are matched in memory rather than with an `in` query so this
 * stays clear of Firestore's per-query `in` limits.
 */
export const getIncomingBookings = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();

  const [myServices, myRides] = await Promise.all([
    db.collection(SERVICES_COLLECTION).where("userId", "==", req.uid).limit(100).get(),
    db.collection(RIDES_COLLECTION).where("driverId", "==", req.uid).limit(100).get(),
  ]);

  const myServiceIds = new Set(myServices.docs.map((doc) => doc.id));
  const myRideIds = new Set(myRides.docs.map((doc) => doc.id));

  if (myServiceIds.size === 0 && myRideIds.size === 0) {
    res.status(200).json({ bookings: [] });
    return;
  }

  const snapshot = await db.collection(BOOKINGS_COLLECTION).limit(500).get();
  const bookings = snapshot.docs
    .map((doc) => doc.data())
    .filter(
      (booking) =>
        booking.userId !== req.uid &&
        ((booking.serviceId && myServiceIds.has(booking.serviceId)) ||
          (booking.rideId && myRideIds.has(booking.rideId)))
    );

  res.status(200).json({ bookings });
});

/** DELETE /api/bookings/:id - cancel a booking you made. */
export const cancelBooking = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const ref = db.collection(BOOKINGS_COLLECTION).doc(req.params.id);
  const snapshot = await ref.get();
  if (!snapshot.exists) {
    throw new ApiError(404, `Booking ${req.params.id} not found`);
  }
  if (snapshot.data()?.userId !== req.uid) {
    throw new ApiError(403, "You may only cancel your own bookings");
  }

  await ref.delete();
  res.status(204).send();
});

/** PUT /api/bookings/:id - update booking status (Accepted/Declined/Completed). */
export const updateBookingStatus = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const { status } = req.body;
  const allowed = ["Pending", "Accepted", "Declined", "Completed"];
  if (!allowed.includes(status)) {
    throw new ApiError(400, `status must be one of ${allowed.join(", ")}`);
  }

  const db = getFirestore();
  const ref = db.collection(BOOKINGS_COLLECTION).doc(req.params.id);
  const snapshot = await ref.get();
  if (!snapshot.exists) {
    throw new ApiError(404, `Booking ${req.params.id} not found`);
  }

  // Only the two people actually involved may move a booking along: the
  // provider/driver being booked, or the student who made the booking.
  const booking = snapshot.data() as FirebaseFirestore.DocumentData;
  const providerUid = await findBookingOwnerUid(db, booking);
  if (booking.userId !== req.uid && providerUid !== req.uid) {
    throw new ApiError(403, "You may only update bookings on your own listings");
  }

  await ref.update({ status, updatedAt: admin.firestore.FieldValue.serverTimestamp() });
  const updated = await ref.get();
  res.status(200).json({ booking: updated.data() });
});
