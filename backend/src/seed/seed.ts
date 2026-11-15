/**
 * Seeds Firebase Auth + Firestore with the sample data in ./seedData.ts, as
 * worked out by ./plan.ts. Firestore has no explicit "create collection"
 * step - a collection exists as soon as it holds a document - so writing
 * these documents is what "creates" the collections.
 *
 * Idempotent: re-running this is safe. Auth users are looked up by email
 * before creating, and every Firestore document uses a deterministic id
 * (the seed data's own `id`, or the student's Auth uid) with `.set()`, so
 * reruns overwrite the same documents instead of duplicating them. Seed
 * documents from older versions of the data are removed.
 *
 * Each seeded profile's rating, points and badges are worked out last, from
 * the reviews and award ledger actually in the database - so anything a
 * student did in the app since the last seed still counts, and the numbers
 * always match what the profile shows underneath them.
 */
import * as admin from "firebase-admin";
import { getAuth, getFirestore } from "../config/firebase";
import { serviceSearchTokens } from "../utils/searchTokens";
import { logger } from "../utils/logger";
import { AwardAction, awardId, buildSeedPlan, profileStats } from "./plan";
import { seedServices, seedStudents, WEEKDAYS, seedPassword } from "./seedData";

/** Carpools without set days run on weekdays (codes match RideSchedule.kt in the app). */
export const CARPOOL_WEEKDAYS = WEEKDAYS;

const ts = (d: Date) => admin.firestore.Timestamp.fromDate(d);

async function getOrCreateAuthUser(email: string, password: string, displayName: string): Promise<string> {
  const auth = getAuth();
  try {
    const existing = await auth.getUserByEmail(email);
    return existing.uid;
  } catch (err) {
    const isNotFound = (err as { code?: string }).code === "auth/user-not-found";
    if (!isNotFound) throw err;
  }
  const created = await auth.createUser({ email, password, displayName, emailVerified: true });
  return created.uid;
}

export async function seedDatabase(): Promise<void> {
  const db = getFirestore();
  const now = new Date();
  const plan = buildSeedPlan(now);
  const password = seedPassword();

  // 1. Firebase Auth accounts + matching users/{uid} profiles. The numbers
  // (rating, points, badges) are filled in at the end, in step 8.
  const uidByEmail = new Map<string, string>();
  for (const student of seedStudents) {
    const uid = await getOrCreateAuthUser(student.email, password, `${student.firstName} ${student.lastName}`);
    uidByEmail.set(student.email, uid);
    const userRef = db.collection("users").doc(uid);
    const existing = await userRef.get();
    await userRef.set(
      {
        userId: uid,
        firstName: student.firstName,
        lastName: student.lastName,
        university: student.university,
        email: student.email,
        phoneNumber: student.phoneNumber,
        transportRole: student.transportRole,
        skills: student.skills,
        fcmTokens: [],
        // Driver verification: what the admin would have set after the in-person check.
        driverStatus: student.driverStatus,
        vehicle: student.vehicle ?? admin.firestore.FieldValue.delete(),
        licenceExpiry: student.licenceExpiry ?? admin.firestore.FieldValue.delete(),
        driverRejectReason: "",
        createdAt: existing.exists ? existing.data()?.createdAt ?? ts(now) : ts(now),
        updatedAt: ts(now),
      },
      { merge: true },
    );
  }
  const uid = (email: string): string => {
    const id = uidByEmail.get(email);
    if (!id) throw new Error(`Seed data references unknown student email: ${email}`);
    return id;
  };

  // 2. Services. They index their provider's name too, so students can be searched for.
  for (const service of seedServices) {
    const owner = seedStudents.find((s) => s.email === service.ownerEmail);
    const ownerName = owner ? `${owner.firstName} ${owner.lastName}` : "";
    const ref = db.collection("services").doc(service.id);
    const existing = await ref.get();
    await ref.set({
      serviceId: service.id,
      userId: uid(service.ownerEmail),
      title: service.title,
      description: service.description,
      category: service.category,
      price: service.price,
      availability: service.availability,
      searchTokens: serviceSearchTokens(service.title, service.description, service.category, ownerName),
      createdAt: existing.exists ? existing.data()?.createdAt ?? ts(now) : ts(now),
      updatedAt: ts(now),
    });
  }

  // 3. Rides, with seats left after the seeded bookings that hold one.
  for (const ride of plan.rides) {
    const ref = db.collection("rides").doc(ride.id);
    const existing = await ref.get();
    await ref.set({
      rideId: ride.id,
      driverId: uid(ride.driverEmail),
      pickupLocation: ride.pickupLocation,
      pickupLat: ride.pickupLat,
      pickupLng: ride.pickupLng,
      destination: ride.destination,
      destinationLat: ride.destinationLat,
      destinationLng: ride.destinationLng,
      date: ride.date,
      time: ride.time,
      availableSeats: ride.availableSeats,
      price: ride.price,
      isCarpool: ride.isCarpool,
      recurringDays: ride.recurringDays,
      createdAt: existing.exists ? existing.data()?.createdAt ?? ts(now) : ts(now),
      updatedAt: ts(now),
    });
  }

  // 4. Bookings - set, not merged, so fields from an older seed don't linger.
  // Each carries providerId (the listing's owner) so both parties can query it.
  for (const booking of plan.bookings) {
    await db.collection("bookings").doc(booking.id).set({
      bookingId: booking.id,
      userId: uid(booking.userEmail),
      providerId: uid(booking.providerEmail),
      ...(booking.serviceId ? { serviceId: booking.serviceId } : {}),
      ...(booking.rideId ? { rideId: booking.rideId } : {}),
      status: booking.status,
      price: booking.price,
      ...(booking.scheduledFor ? { scheduledFor: ts(booking.scheduledFor) } : {}),
      ...(booking.note ? { note: booking.note } : {}),
      createdAt: ts(booking.createdAt),
      updatedAt: ts(booking.updatedAt),
    });
  }

  // 5. Messages.
  for (const message of plan.messages) {
    await db.collection("messages").doc(message.id).set({
      messageId: message.id,
      senderId: uid(message.senderEmail),
      receiverId: uid(message.receiverEmail),
      message: message.message,
      read: message.read,
      timestamp: ts(message.timestamp),
    });
  }

  // 6. Written reviews - one per completed booking, by its booker.
  for (const rating of plan.ratings) {
    await db.collection("ratings").doc(rating.bookingId).set({
      bookingId: rating.bookingId,
      raterId: uid(rating.raterEmail),
      targetId: uid(rating.targetEmail),
      stars: rating.stars,
      comment: rating.comment,
      createdAt: ts(rating.createdAt),
    });
  }

  // 7. The award ledger behind each profile's points (users/{uid}/awards/{ACTION_sourceId}).
  const seedSourceIds = new Set(plan.awards.map((a) => a.sourceId));
  for (const award of plan.awards) {
    await db.collection("users").doc(uid(award.userEmail)).collection("awards").doc(awardId(award)).set({
      action: award.action,
      sourceId: award.sourceId,
      points: award.points,
      createdAt: ts(award.createdAt),
    });
  }

  // Clean-up: seed documents from older versions of the data. Only the
  // seed's own ids are touched (they all start with these prefixes) -
  // anything students created in the app has a random id.
  await removeStaleSeedDocs("services", "svc-", new Set(seedServices.map((s) => s.id)));
  await removeStaleSeedDocs("rides", "ride-", new Set(plan.rides.map((r) => r.id)));
  await removeStaleSeedDocs("bookings", "booking-", new Set(plan.bookings.map((b) => b.id)));
  await removeStaleSeedDocs("messages", "msg-", new Set(plan.messages.map((m) => m.id)));
  await removeStaleSeedDocs("ratings", "booking-", new Set(plan.ratings.map((r) => r.bookingId)));

  // 8. Each seeded profile's numbers, from what's really in the database now:
  // every review about them and every award in their ledger.
  for (const student of seedStudents) {
    const userId = uid(student.email);
    const userRef = db.collection("users").doc(userId);
    const awardDocs = (await userRef.collection("awards").get()).docs;
    // Awards for seed listings or bookings that no longer exist go too.
    for (const doc of awardDocs) {
      const sourceId = String(doc.data().sourceId ?? "");
      if (/^(svc|ride|booking)-/.test(sourceId) && !seedSourceIds.has(sourceId)) await doc.ref.delete();
    }
    const awards = (await userRef.collection("awards").get()).docs.map((doc) => ({
      action: doc.data().action as AwardAction,
      sourceId: String(doc.data().sourceId ?? ""),
    }));
    const stars = (await db.collection("ratings").where("targetId", "==", userId).get()).docs
      .map((doc) => Number(doc.data().stars ?? 0));
    const stats = profileStats(stars, awards);
    await userRef.update({
      rating: stats.rating,
      ratingSum: stats.ratingSum,
      ratingCount: stats.ratingCount,
      points: stats.points,
      awardCounts: stats.awardCounts,
      badges: stats.badges,
    });
  }
}

async function removeStaleSeedDocs(collection: string, prefix: string, keep: Set<string>): Promise<void> {
  const snapshot = await getFirestore().collection(collection).get();
  const stale = snapshot.docs.filter((doc) => doc.id.startsWith(prefix) && !keep.has(doc.id));
  for (const doc of stale) await doc.ref.delete();
  if (stale.length > 0) logger.info(`Removed ${stale.length} old seed document(s) from ${collection}.`);
}

/** True if the `users` collection has no documents yet - used to auto-seed a brand new Firebase project on server launch. */
export async function isDatabaseEmpty(): Promise<boolean> {
  const snapshot = await getFirestore().collection("users").limit(1).get();
  return snapshot.empty;
}
