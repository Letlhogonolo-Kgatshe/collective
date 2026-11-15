/**
 * One-off data upgrade for documents written before the current app
 * version. Safe to re-run - every step is idempotent.
 *
 *  1. Services: rebuild `searchTokens` (now including the provider's name and
 *     mid-word fragments of the title) so the app's search finds them.
 *  2. Carpools without `recurringDays` get Mon-Fri, so the Carpool tab can
 *     say when they run.
 *  3. Seeded one-off trips whose date has passed are rolled forward (as
 *     `npm run seed` would), so the Route tab isn't all "Departed".
 *
 *   npm run backfill
 */
import dotenv from "dotenv";
dotenv.config();

import { getFirestore } from "../config/firebase";
import { CARPOOL_WEEKDAYS } from "../seed/seed";
import { seedRides } from "../seed/seedData";
import { logger } from "../utils/logger";
import { serviceSearchTokens } from "../utils/searchTokens";

async function backfill(): Promise<void> {
  const db = getFirestore();

  // 1. Search tokens, with provider names.
  const services = await db.collection("services").get();
  const names = new Map<string, string>();
  for (const doc of services.docs) {
    const data = doc.data();
    const ownerId = String(data.userId ?? "");
    if (ownerId && !names.has(ownerId)) {
      const owner = (await db.collection("users").doc(ownerId).get()).data();
      names.set(ownerId, owner ? `${owner.firstName ?? ""} ${owner.lastName ?? ""}`.trim() : "");
    }
    await doc.ref.update({
      searchTokens: serviceSearchTokens(
        String(data.title ?? ""),
        String(data.description ?? ""),
        String(data.category ?? "other"),
        names.get(ownerId) ?? "",
      ),
    });
  }
  logger.info(`Search tokens rebuilt for ${services.size} service(s).`);

  // 2 + 3. Rides.
  const today = new Date().toISOString().slice(0, 10);
  const seedOffsets = new Map(seedRides.map((ride) => [ride.id, ride.daysFromNow]));
  const rides = await db.collection("rides").get();
  let carpoolsFixed = 0;
  let tripsRolled = 0;
  for (const doc of rides.docs) {
    const data = doc.data();
    if (data.isCarpool === true && !(Array.isArray(data.recurringDays) && data.recurringDays.length > 0)) {
      await doc.ref.update({ recurringDays: CARPOOL_WEEKDAYS });
      carpoolsFixed++;
    }
    const offset = seedOffsets.get(doc.id);
    // Only trips meant to be ahead - the seeded past trip stays in the past.
    if (data.isCarpool !== true && offset !== undefined && offset >= 0 && typeof data.date === "string" && data.date < today) {
      const date = new Date();
      date.setDate(date.getDate() + offset);
      await doc.ref.update({ date: date.toISOString().slice(0, 10) });
      tripsRolled++;
    }
  }
  logger.info(`Carpool days added to ${carpoolsFixed} ride(s); ${tripsRolled} seeded trip date(s) rolled forward.`);
}

backfill().catch((err) => {
  const error = err instanceof Error ? { message: err.message, stack: err.stack } : err;
  logger.error("Backfill failed", error);
  process.exitCode = 1;
});
