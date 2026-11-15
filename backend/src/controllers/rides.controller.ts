import { Response } from "express";
import * as admin from "firebase-admin";
import { getFirestore } from "../config/firebase";
import { AuthenticatedRequest } from "../middleware/auth";
import { asyncHandler, ApiError } from "../middleware/errorHandler";

const RIDES_COLLECTION = "rides";

/** GET /api/rides?carpool=true - browse available rides (route or carpool view). */
export const getRides = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const { carpool } = req.query as { carpool?: string };

  let query: FirebaseFirestore.Query = db.collection(RIDES_COLLECTION);
  if (carpool !== undefined) {
    query = query.where("isCarpool", "==", carpool === "true");
  }

  const snapshot = await query.limit(100).get();
  res.status(200).json({ rides: snapshot.docs.map((doc) => doc.data()) });
});

/** GET /api/rides/:id - ride details. */
export const getRideById = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const snapshot = await db.collection(RIDES_COLLECTION).doc(req.params.id).get();
  if (!snapshot.exists) {
    throw new ApiError(404, `Ride ${req.params.id} not found`);
  }
  res.status(200).json({ ride: snapshot.data() });
});

/** POST /api/rides - offer a ride as a driver. */
export const createRide = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const ref = db.collection(RIDES_COLLECTION).doc();
  const now = admin.firestore.FieldValue.serverTimestamp();

  const ride = {
    rideId: ref.id,
    driverId: req.uid,
    pickupLocation: req.body.pickupLocation,
    destination: req.body.destination,
    date: req.body.date,
    time: req.body.time,
    availableSeats: Number(req.body.availableSeats),
    price: Number(req.body.price),
    isCarpool: Boolean(req.body.isCarpool),
    createdAt: now,
    updatedAt: now,
  };

  await ref.set(ride);
  res.status(201).json({ ride });
});

/** PUT /api/rides/:id - update a ride (driver only), e.g. decrement seats on booking. */
export const updateRide = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const ref = db.collection(RIDES_COLLECTION).doc(req.params.id);
  const snapshot = await ref.get();
  if (!snapshot.exists) {
    throw new ApiError(404, `Ride ${req.params.id} not found`);
  }
  if (snapshot.data()?.driverId !== req.uid) {
    throw new ApiError(403, "You may only edit your own rides");
  }

  const allowedFields = ["pickupLocation", "destination", "date", "time", "availableSeats", "price"];
  const updates: Record<string, unknown> = {};
  for (const field of allowedFields) {
    if (req.body[field] !== undefined) updates[field] = req.body[field];
  }
  updates.updatedAt = admin.firestore.FieldValue.serverTimestamp();

  await ref.update(updates);
  const updated = await ref.get();
  res.status(200).json({ ride: updated.data() });
});

/** DELETE /api/rides/:id - remove a ride offer (driver only). */
export const deleteRide = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const ref = db.collection(RIDES_COLLECTION).doc(req.params.id);
  const snapshot = await ref.get();
  if (!snapshot.exists) {
    throw new ApiError(404, `Ride ${req.params.id} not found`);
  }
  if (snapshot.data()?.driverId !== req.uid) {
    throw new ApiError(403, "You may only delete your own rides");
  }

  await ref.delete();
  res.status(204).send();
});
