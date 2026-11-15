import { buildSeedPlan, matchesDays, profileStats, slotDate } from "../src/seed/plan";
import { SEED_ADMIN_EMAIL, seedPlaces, seedServices, seedStudents } from "../src/seed/seedData";

// The seed's data must agree with itself and with the app's rules: every
// number is derived, every date runs in order, every slot fits the service.
// Checked from every day of a week, mornings and evenings, so weekend handling is covered.
const seedTimes = Array.from({ length: 7 }, (_, i) => new Date(2026, 9, 5 + i, i % 2 === 0 ? 8 : 19, 0));

describe.each(seedTimes)("seed plan made at %s", (now) => {
  const plan = buildSeedPlan(now);

  it("reviews only completed bookings, once each, by the booker about the provider", () => {
    const bookings = new Map(plan.bookings.map((b) => [b.id, b]));
    const ids = plan.ratings.map((r) => r.bookingId);
    expect(new Set(ids).size).toBe(ids.length);
    for (const rating of plan.ratings) {
      const booking = bookings.get(rating.bookingId)!;
      expect(booking.status).toBe("Completed");
      expect(rating.raterEmail).toBe(booking.userEmail);
      expect(rating.targetEmail).toBe(booking.providerEmail);
      expect(rating.createdAt.getTime()).toBeGreaterThanOrEqual(booking.updatedAt.getTime());
      expect(rating.createdAt.getTime()).toBeLessThan(now.getTime());
    }
  });

  it("gives every provider and driver real reviews, matching their rating count", () => {
    const providers = new Set([
      ...seedServices.map((s) => s.ownerEmail),
      ...plan.rides.map((r) => r.driverEmail),
    ]);
    for (const email of providers) {
      const reviews = plan.ratings.filter((r) => r.targetEmail === email);
      const stats = plan.stats.get(email)!;
      expect(reviews.length).toBeGreaterThanOrEqual(2);
      expect(stats.ratingCount).toBe(reviews.length);
      expect(stats.ratingSum).toBe(reviews.reduce((sum, r) => sum + r.stars, 0));
    }
  });

  it("puts every service slot on a day and hour the service is available", () => {
    for (const booking of plan.bookings.filter((b) => b.scheduledFor)) {
      const service = seedServices.find((s) => s.id === booking.serviceId)!;
      expect(matchesDays(booking.scheduledFor!, service.slotDays)).toBe(true);
      expect(booking.scheduledFor!.getHours()).toBe(service.slotHour);
      // Open bookings ask for a time still ahead; completed ones were in the past.
      if (booking.status === "Completed") expect(booking.scheduledFor! < now).toBe(true);
      else expect(booking.scheduledFor! > now).toBe(true);
    }
  });

  it("runs every booking's timestamps in order, none in the future", () => {
    for (const booking of plan.bookings) {
      expect(booking.createdAt.getTime()).toBeLessThanOrEqual(booking.updatedAt.getTime());
      expect(booking.updatedAt.getTime()).toBeLessThanOrEqual(now.getTime());
    }
    // No provider is booked twice for the same slot.
    const slots = plan.bookings.filter((b) => b.scheduledFor).map((b) => `${b.providerEmail} ${b.scheduledFor!.getTime()}`);
    expect(new Set(slots).size).toBe(slots.length);
    // Different times, so "newest first" really sorts.
    expect(new Set(plan.bookings.map((b) => b.createdAt.getTime())).size).toBe(plan.bookings.length);
  });

  it("takes a seat for every accepted or completed booking", () => {
    const seats = new Map(plan.rides.map((r) => [r.id, r.availableSeats]));
    expect(seats.get("ride-uct-airport-past")).toBe(0);
    expect(seats.get("ride-seapoint-uct")).toBe(1);
    expect(seats.get("ride-bellville-canalwalk")).toBe(3); // a pending request holds no seat
    for (const ride of plan.rides) expect(ride.availableSeats).toBeGreaterThanOrEqual(0);
  });

  it("dates trips relative to seeding: carpools started earlier, one trip already past", () => {
    const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}-${String(now.getDate()).padStart(2, "0")}`;
    for (const ride of plan.rides) {
      if (ride.isCarpool) {
        expect(ride.date < today).toBe(true);
        expect(ride.recurringDays.length).toBeGreaterThan(0);
      }
    }
    expect(plan.rides.find((r) => r.id === "ride-uct-airport-past")!.date < today).toBe(true);
    expect(plan.rides.filter((r) => !r.isCarpool && r.date >= today).length).toBeGreaterThanOrEqual(5);
  });

  it("sends messages in order with the bookings they talk about", () => {
    const at = (id: string) => plan.messages.find((m) => m.id === id)!.timestamp.getTime();
    const booking = (id: string) => plan.bookings.find((b) => b.id === id)!;
    expect(at("msg-naledi-aisha-1")).toBeGreaterThan(booking("booking-aisha-calculus").updatedAt.getTime());
    expect(at("msg-aisha-naledi-1")).toBeLessThan(booking("booking-aisha-calculus").createdAt.getTime());
    expect(at("msg-lerato-naledi-1")).toBeGreaterThan(booking("booking-lerato-ride-cbd").createdAt.getTime());
  });
});

describe("seed data", () => {
  const plan = buildSeedPlan(new Date(2026, 9, 6, 12, 0));

  it("works out points and badges from the award ledger", () => {
    for (const [email, stats] of plan.stats) {
      const awards = plan.awards.filter((a) => a.userEmail === email);
      expect(stats.points).toBe(awards.reduce((sum, a) => sum + a.points, 0));
    }
    // Naledi offers five rides: Road Warrior. Aisha has 6 trades at 5.0 stars: Five Star.
    expect(plan.stats.get("naledi.mokoena@collective.test")!.badges).toContain("road_warrior");
    expect(plan.stats.get("aisha.patel@collective.test")!.badges).toContain("five_star");
    // Nobody has the ten trades Community Builder needs.
    for (const stats of plan.stats.values()) expect(stats.badges).not.toContain("community_builder");
  });

  it("keeps the admin out of everything but moderation", () => {
    expect(plan.stats.get(SEED_ADMIN_EMAIL)!.points).toBe(0);
    expect(plan.rides.some((r) => r.driverEmail === SEED_ADMIN_EMAIL)).toBe(false);
    expect(plan.bookings.some((b) => b.userEmail === SEED_ADMIN_EMAIL || b.providerEmail === SEED_ADMIN_EMAIL)).toBe(false);
    expect(seedStudents.find((s) => s.email === SEED_ADMIN_EMAIL)!.driverStatus).toBe("none");
  });

  it("gives every place one name and its own pin", () => {
    const places = Object.values(seedPlaces);
    expect(new Set(places.map((p) => p.name)).size).toBe(places.length);
    expect(new Set(places.map((p) => `${p.lat},${p.lng}`)).size).toBe(places.length);
  });

  it("only has trips worth taking (over 2 km)", () => {
    for (const ride of plan.rides) {
      const km = Math.hypot((ride.pickupLat - ride.destinationLat) * 111, (ride.pickupLng - ride.destinationLng) * 92);
      expect(km).toBeGreaterThan(2);
    }
  });
});

describe("profile stats and slots", () => {
  it("averages reviews to one decimal and leaves the unrated at zero", () => {
    expect(profileStats([4, 5, 5], []).rating).toBe(4.7);
    expect(profileStats([], []).rating).toBe(0);
  });

  it("finds the next weekend slot from a Friday, and the last weekday slot before a Sunday", () => {
    const friday = new Date(2026, 9, 9, 12, 0);
    expect(slotDate(friday, 0, "weekend", 10).getDay()).toBe(6);
    const sunday = new Date(2026, 9, 11, 12, 0);
    const past = slotDate(sunday, -1, "weekday", 18);
    expect(past.getDay()).toBe(5);
    expect(past < sunday).toBe(true);
  });
});
