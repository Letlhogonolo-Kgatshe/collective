/**
 * Turns the plain facts in ./seedData.ts into the documents the seed writes,
 * working out everything that follows from them so nothing contradicts
 * anything else:
 *  - ratings, rating counts and averages from the written reviews;
 *  - points, award counts and badges from the award ledger, using the same
 *    amounts and thresholds as firestore.rules and GamificationEngine.kt;
 *  - seats left = the car's seats minus accepted and completed bookings;
 *  - dates relative to the moment of seeding: trips, carpool start days,
 *    service slots on days the service is actually available, and
 *    timestamps that run in order (booked -> answered -> reviewed).
 *
 * Pure (no Firebase), so tests/seedPlan.test.ts can check all of it.
 */
import {
  CARPOOL_STARTED_DAYS_AGO,
  seedBookings,
  seedMessages,
  seedPlaces,
  seedRatings,
  seedRides,
  seedServices,
  seedStudents,
  SeedBooking,
  SlotDays,
} from "./seedData";

// ---- Gamification - mirrors firestore.rules (awardPoints, badgesValid) and GamificationEngine.kt.

export type AwardAction = "SERVICE_CREATED" | "RIDE_OFFERED" | "BOOKING_COMPLETED" | "TRANSACTION_COMPLETED";

export const AWARD_POINTS: Record<AwardAction, number> = {
  SERVICE_CREATED: 15,
  RIDE_OFFERED: 15,
  BOOKING_COMPLETED: 10,
  TRANSACTION_COMPLETED: 25,
};

export interface AwardEntry {
  action: AwardAction;
  sourceId: string;
}

export interface ProfileStats {
  rating: number;
  ratingSum: number;
  ratingCount: number;
  points: number;
  awardCounts: Partial<Record<AwardAction, number>>;
  badges: string[];
}

/** A profile's numbers from its reviews' stars and its award ledger - nothing typed in by hand. */
export function profileStats(stars: number[], awards: AwardEntry[]): ProfileStats {
  const ratingSum = stars.reduce((sum, s) => sum + s, 0);
  const ratingCount = stars.length;
  const awardCounts: Partial<Record<AwardAction, number>> = {};
  for (const award of awards) awardCounts[award.action] = (awardCounts[award.action] ?? 0) + 1;
  const trades = (awardCounts.BOOKING_COMPLETED ?? 0) + (awardCounts.TRANSACTION_COMPLETED ?? 0);
  const badges: string[] = [];
  if (trades >= 1) badges.push("first_trade");
  if (trades >= 10) badges.push("community_builder");
  if ((awardCounts.RIDE_OFFERED ?? 0) >= 5) badges.push("road_warrior");
  if (trades >= 5 && ratingCount > 0 && ratingSum >= 4.8 * ratingCount) badges.push("five_star");
  return {
    rating: ratingCount > 0 ? Math.round((ratingSum / ratingCount) * 10) / 10 : 0,
    ratingSum,
    ratingCount,
    points: awards.reduce((sum, a) => sum + AWARD_POINTS[a.action], 0),
    awardCounts,
    badges,
  };
}

export function awardId(award: AwardEntry): string {
  return `${award.action}_${award.sourceId}`;
}

// ---- Dates

const HOUR = 60 * 60 * 1000;

/** Local date [days] from [now] at [hour]:[minute]. */
export function dayAt(now: Date, days: number, hour: number, minute = 0): Date {
  const d = new Date(now);
  d.setDate(d.getDate() + days);
  d.setHours(hour, minute, 0, 0);
  return d;
}

export function isoDate(d: Date): string {
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function matchesDays(d: Date, days: SlotDays): boolean {
  const weekday = d.getDay() >= 1 && d.getDay() <= 5;
  return days === "any" || (days === "weekday" ? weekday : !weekday);
}

/**
 * A slot on a day the service is available: [inDays] >= 0 is the first such
 * day on or after now + inDays (and still ahead of now); negative is the
 * last such day on or before now + inDays.
 */
export function slotDate(now: Date, inDays: number, days: SlotDays, hour: number): Date {
  const step = inDays >= 0 ? 1 : -1;
  let d = dayAt(now, inDays, hour);
  while (!matchesDays(d, days) || (step > 0 && d <= now)) d = dayAt(d, step, hour);
  return d;
}

function hoursAgo(now: Date, hours: number): Date {
  return new Date(now.getTime() - hours * HOUR);
}

// ---- The plan

export interface PlannedRide {
  id: string;
  driverEmail: string;
  pickupLocation: string;
  pickupLat: number;
  pickupLng: number;
  destination: string;
  destinationLat: number;
  destinationLng: number;
  date: string;
  time: string;
  availableSeats: number;
  price: number;
  isCarpool: boolean;
  recurringDays: string[];
}

export interface PlannedBooking {
  id: string;
  userEmail: string;
  providerEmail: string;
  serviceId?: string;
  rideId?: string;
  status: SeedBooking["status"];
  price: number;
  scheduledFor?: Date;
  note?: string;
  createdAt: Date;
  updatedAt: Date;
}

export interface PlannedRating {
  bookingId: string;
  raterEmail: string;
  targetEmail: string;
  stars: number;
  comment: string;
  createdAt: Date;
}

export interface PlannedAward extends AwardEntry {
  userEmail: string;
  points: number;
  createdAt: Date;
}

export interface PlannedMessage {
  id: string;
  senderEmail: string;
  receiverEmail: string;
  message: string;
  read: boolean;
  timestamp: Date;
}

export interface SeedPlan {
  rides: PlannedRide[];
  bookings: PlannedBooking[];
  ratings: PlannedRating[];
  awards: PlannedAward[];
  messages: PlannedMessage[];
  /** By email: what each seeded profile's numbers come to from the seed alone. */
  stats: Map<string, ProfileStats>;
}

export function buildSeedPlan(now: Date = new Date()): SeedPlan {
  const servicesById = new Map(seedServices.map((s) => [s.id, s]));
  const ridesById = new Map(seedRides.map((r) => [r.id, r]));
  const emails = new Set(seedStudents.map((s) => s.email));
  const requireEmail = (email: string) => {
    if (!emails.has(email)) throw new Error(`Seed data references unknown student ${email}`);
    return email;
  };

  // Bookings, with their times worked out.
  const bookings: PlannedBooking[] = seedBookings.map((b) => {
    const service = b.serviceId ? servicesById.get(b.serviceId) : undefined;
    const ride = b.rideId ? ridesById.get(b.rideId) : undefined;
    if (!service && !ride) throw new Error(`Seed booking ${b.id} references an unknown service/ride`);
    const providerEmail = requireEmail(service ? service.ownerEmail : ride!.driverEmail);
    if (providerEmail === requireEmail(b.userEmail)) throw new Error(`Seed booking ${b.id} books its own listing`);

    const scheduledFor = service && b.slotInDays !== undefined
      ? slotDate(now, b.slotInDays, service.slotDays, service.slotHour)
      : undefined;
    const slotPast = scheduledFor !== undefined && scheduledFor < now;
    // A slot that's already been (and gone) was booked a few days before it.
    const createdAt = slotPast ? new Date(scheduledFor!.getTime() - 72 * HOUR) : hoursAgo(now, b.bookedHoursAgo);
    let updatedAt: Date;
    if (b.status === "Pending") {
      updatedAt = createdAt;
    } else if (b.status === "Completed" && scheduledFor) {
      updatedAt = new Date(scheduledFor.getTime() + 2 * HOUR);
    } else if (b.status === "Completed" && ride && !ride.isCarpool) {
      updatedAt = new Date(dayAt(now, ride.daysFromNow ?? 0, ...hourMinute(ride.time)).getTime() + 2 * HOUR);
    } else {
      if (b.answeredHoursAgo === undefined) throw new Error(`Seed booking ${b.id} needs answeredHoursAgo`);
      updatedAt = hoursAgo(now, b.answeredHoursAgo);
    }
    if (updatedAt < createdAt || updatedAt > now) throw new Error(`Seed booking ${b.id} is answered before it was made, or in the future`);
    return {
      id: b.id,
      userEmail: b.userEmail,
      providerEmail,
      serviceId: b.serviceId,
      rideId: b.rideId,
      status: b.status,
      price: service ? service.price : ride!.price,
      scheduledFor,
      note: b.note,
      createdAt,
      updatedAt,
    };
  });
  const bookingsById = new Map(bookings.map((b) => [b.id, b]));

  // Rides: dates, and seats left after the bookings that hold one.
  const rides: PlannedRide[] = seedRides.map((r) => {
    const from = seedPlaces[r.from];
    const to = seedPlaces[r.to];
    const seatsTaken = bookings.filter((b) => b.rideId === r.id && (b.status === "Accepted" || b.status === "Completed")).length;
    const availableSeats = r.capacity - seatsTaken;
    if (availableSeats < 0) throw new Error(`Seed ride ${r.id} has more passengers than seats`);
    return {
      id: r.id,
      driverEmail: requireEmail(r.driverEmail),
      pickupLocation: from.name,
      pickupLat: from.lat,
      pickupLng: from.lng,
      destination: to.name,
      destinationLat: to.lat,
      destinationLng: to.lng,
      // A carpool's date is the day it started running.
      date: isoDate(dayAt(now, r.isCarpool ? -CARPOOL_STARTED_DAYS_AGO : r.daysFromNow ?? 0, 0)),
      time: r.time,
      availableSeats,
      price: r.price,
      isCarpool: r.isCarpool,
      recurringDays: r.isCarpool ? r.recurringDays ?? [] : [],
    };
  });

  // Reviews: one per completed booking, by its booker, about its provider/driver.
  const ratedIds = new Set<string>();
  const ratings: PlannedRating[] = seedRatings.map((r) => {
    const booking = bookingsById.get(r.bookingId);
    if (!booking || booking.status !== "Completed") throw new Error(`Seed rating ${r.bookingId} must rate a completed seed booking`);
    if (ratedIds.has(r.bookingId)) throw new Error(`Seed booking ${r.bookingId} is rated twice`);
    if (!Number.isInteger(r.stars) || r.stars < 1 || r.stars > 5 || r.comment.length > 300) {
      throw new Error(`Seed rating ${r.bookingId} breaks the review rules`);
    }
    ratedIds.add(r.bookingId);
    const reviewed = new Date(Math.min(booking.updatedAt.getTime() + 3 * HOUR, now.getTime() - 10 * 60 * 1000));
    return {
      bookingId: r.bookingId,
      raterEmail: booking.userEmail,
      targetEmail: booking.providerEmail,
      stars: r.stars,
      comment: r.comment,
      createdAt: reviewed,
    };
  });

  // The award ledger: listing a service, offering a ride, and both sides of each completed booking.
  const listedAt = dayAt(now, -21, 12);
  const awards: PlannedAward[] = [
    ...seedServices.map((s) => ({ userEmail: s.ownerEmail, action: "SERVICE_CREATED" as const, sourceId: s.id, createdAt: listedAt })),
    ...seedRides.map((r) => ({ userEmail: r.driverEmail, action: "RIDE_OFFERED" as const, sourceId: r.id, createdAt: listedAt })),
    ...bookings.filter((b) => b.status === "Completed").flatMap((b) => [
      { userEmail: b.userEmail, action: "BOOKING_COMPLETED" as const, sourceId: b.id, createdAt: b.updatedAt },
      { userEmail: b.providerEmail, action: "TRANSACTION_COMPLETED" as const, sourceId: b.id, createdAt: b.updatedAt },
    ]),
  ].map((a) => ({ ...a, points: AWARD_POINTS[a.action] }));

  const stats = new Map<string, ProfileStats>();
  for (const student of seedStudents) {
    stats.set(
      student.email,
      profileStats(
        ratings.filter((r) => r.targetEmail === student.email).map((r) => r.stars),
        awards.filter((a) => a.userEmail === student.email),
      ),
    );
  }

  const messages: PlannedMessage[] = seedMessages.map((m) => ({
    id: m.id,
    senderEmail: requireEmail(m.senderEmail),
    receiverEmail: requireEmail(m.receiverEmail),
    message: m.message,
    read: m.read,
    timestamp: new Date(now.getTime() - m.minutesAgo * 60 * 1000),
  }));

  return { rides, bookings, ratings, awards, messages, stats };
}

function hourMinute(time: string): [number, number] {
  const [h, m] = time.split(":").map(Number);
  return [h, m];
}
