import { Response } from "express";
import * as admin from "firebase-admin";
import { getFirestore } from "../config/firebase";
import { AuthenticatedRequest } from "../middleware/auth";
import { asyncHandler, ApiError } from "../middleware/errorHandler";

const SERVICES_COLLECTION = "services";

/** GET /api/services?category=&search= - browse/search/filter services. */
export const getServices = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const { category, search } = req.query as { category?: string; search?: string };

  let query: FirebaseFirestore.Query = db.collection(SERVICES_COLLECTION);
  if (category && category !== "all") {
    query = query.where("category", "==", category);
  }

  const snapshot = await query.limit(100).get();
  let services = snapshot.docs.map((doc) => doc.data());

  if (search) {
    const term = search.toLowerCase();
    services = services.filter(
      (service) =>
        (service.title as string)?.toLowerCase().includes(term) ||
        (service.description as string)?.toLowerCase().includes(term)
    );
  }

  res.status(200).json({ services });
});

/** GET /api/services/:id - service details. */
export const getServiceById = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const snapshot = await db.collection(SERVICES_COLLECTION).doc(req.params.id).get();
  if (!snapshot.exists) {
    throw new ApiError(404, `Service ${req.params.id} not found`);
  }
  res.status(200).json({ service: snapshot.data() });
});

/** POST /api/services - create a service listing. */
export const createService = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const ref = db.collection(SERVICES_COLLECTION).doc();
  const now = admin.firestore.FieldValue.serverTimestamp();

  const service = {
    serviceId: ref.id,
    userId: req.uid,
    title: req.body.title,
    description: req.body.description,
    category: req.body.category,
    price: Number(req.body.price),
    availability: req.body.availability,
    createdAt: now,
    updatedAt: now,
  };

  await ref.set(service);
  res.status(201).json({ service });
});

/** PUT /api/services/:id - update a service (owner only). */
export const updateService = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const ref = db.collection(SERVICES_COLLECTION).doc(req.params.id);
  const snapshot = await ref.get();
  if (!snapshot.exists) {
    throw new ApiError(404, `Service ${req.params.id} not found`);
  }
  if (snapshot.data()?.userId !== req.uid) {
    throw new ApiError(403, "You may only edit your own services");
  }

  const allowedFields = ["title", "description", "category", "price", "availability"];
  const updates: Record<string, unknown> = {};
  for (const field of allowedFields) {
    if (req.body[field] !== undefined) updates[field] = req.body[field];
  }
  updates.updatedAt = admin.firestore.FieldValue.serverTimestamp();

  await ref.update(updates);
  const updated = await ref.get();
  res.status(200).json({ service: updated.data() });
});

/** DELETE /api/services/:id - remove a service (owner only). */
export const deleteService = asyncHandler(async (req: AuthenticatedRequest, res: Response) => {
  const db = getFirestore();
  const ref = db.collection(SERVICES_COLLECTION).doc(req.params.id);
  const snapshot = await ref.get();
  if (!snapshot.exists) {
    throw new ApiError(404, `Service ${req.params.id} not found`);
  }
  if (snapshot.data()?.userId !== req.uid) {
    throw new ApiError(403, "You may only delete your own services");
  }

  await ref.delete();
  res.status(204).send();
});
