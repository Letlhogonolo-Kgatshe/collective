/**
 * Plain sample data for local/dev seeding (see src/scripts/seed.ts). Only the
 * facts live here - who exists, what they offer, who booked what and how
 * they rated it. Everything that follows from those facts (ratings, points,
 * badges, seats left, dates and timestamps) is worked out in ./plan.ts, so
 * the seeded data is always consistent with itself and with the app's rules.
 *
 * All seeded accounts share one password, taken from SEED_PASSWORD in
 * backend/.env when the seed runs (see seedPassword()). It is never committed.
 *
 * What the data shows straight after seeding:
 *  - a dedicated admin account, four verified drivers with their cars, one
 *    driver waiting for the admin's in-person check, and a passenger;
 *  - carpools on different weekdays, one-off trips ahead, and one trip that
 *    has already happened (Transaction history -> Past);
 *  - bookings in every status; service bookings with time slots that match
 *    each service's availability, and notes; an accepted seat on a carpool
 *    that runs every day (Share trip / SOS / departure reminder);
 *  - completed bookings with written reviews - every provider and driver
 *    has two or three - and one completed booking still waiting to be rated.
 */
import { BookingStatus, ServiceCategory } from "../models/types";

/**
 * The password every seeded account gets. Read when the seed runs, not when
 * this module loads, so that backend/.env has already been loaded.
 */
export function seedPassword(): string {
  const value = process.env.SEED_PASSWORD ?? "";
  if (value.length < 8) {
    throw new Error("Set SEED_PASSWORD (at least 8 characters) in backend/.env before seeding.");
  }
  return value;
}

/** Keep in sync with isAdmin() in firestore.rules and COLLECTIVE_ADMIN_EMAILS in android/gradle.properties. */
export const SEED_ADMIN_EMAIL = "admin@collective.test";

export interface SeedVehicle {
  make: string;
  model: string;
  colour: string;
  plate: string;
}

export interface SeedStudent {
  email: string;
  firstName: string;
  lastName: string;
  university: string;
  /** E.164 South African cellphone, or "" for none. */
  phoneNumber: string;
  transportRole: "driver" | "passenger" | "both";
  skills: string[];
  /** Driver verification (checked in person by the admin): none, pending or verified. */
  driverStatus: "none" | "pending" | "verified";
  vehicle?: SeedVehicle;
  /** yyyy-MM-dd - years ahead, so the seeded badges don't lapse. */
  licenceExpiry?: string;
}

export const seedStudents: SeedStudent[] = [
  {
    // Moderation only: approves drivers and reads reports. Not a student, not a driver.
    email: SEED_ADMIN_EMAIL,
    firstName: "Campus",
    lastName: "Admin",
    university: "Collective admin office",
    phoneNumber: "",
    transportRole: "passenger",
    skills: [],
    driverStatus: "none",
  },
  {
    email: "naledi.mokoena@collective.test",
    firstName: "Naledi",
    lastName: "Mokoena",
    university: "IIE Varsity College - Cape Town Campus",
    phoneNumber: "+27821234001",
    transportRole: "driver",
    skills: ["Calculus tutoring", "Driving"],
    driverStatus: "verified",
    vehicle: { make: "Toyota", model: "Corolla", colour: "Silver", plate: "CA 482-913" },
    licenceExpiry: "2030-03-31",
  },
  {
    email: "thabo.dlamini@collective.test",
    firstName: "Thabo",
    lastName: "Dlamini",
    university: "Cape Peninsula University of Technology (CPUT)",
    phoneNumber: "+27731234002",
    transportRole: "both",
    skills: ["Web development", "Guitar lessons"],
    driverStatus: "verified",
    vehicle: { make: "VW", model: "Polo", colour: "White", plate: "CA 123-456" },
    licenceExpiry: "2029-08-15",
  },
  {
    email: "aisha.patel@collective.test",
    firstName: "Aisha",
    lastName: "Patel",
    university: "University of Cape Town (UCT)",
    phoneNumber: "+27841234003",
    transportRole: "passenger",
    skills: ["Graphic design", "Photography"],
    driverStatus: "none",
  },
  {
    email: "sipho.zulu@collective.test",
    firstName: "Sipho",
    lastName: "Zulu",
    university: "Stellenbosch University",
    phoneNumber: "+27611234004",
    transportRole: "driver",
    skills: ["Driving"],
    driverStatus: "verified",
    vehicle: { make: "Hyundai", model: "i20", colour: "Blue", plate: "CL 77-204" },
    licenceExpiry: "2031-01-20",
  },
  {
    email: "lerato.molefe@collective.test",
    firstName: "Lerato",
    lastName: "Molefe",
    university: "University of the Western Cape (UWC)",
    phoneNumber: "+27671234005",
    transportRole: "both",
    skills: ["Essay editing", "Statistics tutoring"],
    // Waiting in the admin's Drivers tab for the in-person check.
    driverStatus: "pending",
    vehicle: { make: "Kia", model: "Picanto", colour: "Red", plate: "CY 554-120" },
    licenceExpiry: "2028-11-30",
  },
  {
    email: "kagiso.sithole@collective.test",
    firstName: "Kagiso",
    lastName: "Sithole",
    university: "IIE Vega - Cape Town Campus",
    phoneNumber: "+27791234006",
    transportRole: "both",
    skills: ["Errand running", "Grocery pickup"],
    driverStatus: "verified",
    vehicle: { make: "Suzuki", model: "Swift", colour: "Grey", plate: "CA 909-311" },
    licenceExpiry: "2029-05-10",
  },
];

/** Which days a service can be booked on - booked slots always fall on one of these. */
export type SlotDays = "weekday" | "weekend" | "any";

export interface SeedService {
  id: string; // deterministic Firestore doc id, for idempotent reseeding
  ownerEmail: string;
  title: string;
  description: string;
  category: ServiceCategory;
  price: number;
  /** Shown on the listing; [slotDays] and [slotHour] are what it means for booked slots. */
  availability: string;
  slotDays: SlotDays;
  slotHour: number;
}

export const seedServices: SeedService[] = [
  {
    id: "svc-calculus-tutoring",
    ownerEmail: "naledi.mokoena@collective.test",
    title: "Calculus & Algebra Tutoring",
    description: "One-on-one help with first- and second-year calculus and linear algebra. Bring your problem sets.",
    category: "academic",
    price: 150,
    availability: "Weekday evenings",
    slotDays: "weekday",
    slotHour: 18,
  },
  {
    id: "svc-portfolio-website",
    ownerEmail: "thabo.dlamini@collective.test",
    title: "Portfolio Website Build",
    description: "A clean, responsive personal portfolio site built and deployed for you - great for job/internship applications.",
    category: "tech",
    price: 450,
    availability: "Weekends",
    slotDays: "weekend",
    slotHour: 10,
  },
  {
    id: "svc-guitar-lessons",
    ownerEmail: "thabo.dlamini@collective.test",
    title: "Beginner Guitar Lessons",
    description: "Learn your first chords and songs in a relaxed hour. Bring your own guitar or borrow mine.",
    category: "creative",
    price: 120,
    availability: "Weekday afternoons",
    slotDays: "weekday",
    slotHour: 15,
  },
  {
    id: "svc-event-poster-design",
    ownerEmail: "aisha.patel@collective.test",
    title: "Event Poster Design",
    description: "Custom poster and social media graphics for society events, res functions, or club nights.",
    category: "creative",
    price: 200,
    availability: "Flexible, 48hr turnaround",
    slotDays: "any",
    slotHour: 13,
  },
  {
    id: "svc-essay-editing",
    ownerEmail: "lerato.molefe@collective.test",
    title: "Essay Proofreading & Editing",
    description: "Grammar, structure, and referencing checks for essays and reports before submission.",
    category: "academic",
    price: 100,
    availability: "Weekday afternoons",
    slotDays: "weekday",
    slotHour: 14,
  },
  {
    id: "svc-stats-tutoring",
    ownerEmail: "lerato.molefe@collective.test",
    title: "Statistics Tutoring (STA1000)",
    description: "Hypothesis tests, regression and R basics, explained slowly with worked examples.",
    category: "academic",
    price: 130,
    availability: "Weekday evenings",
    slotDays: "weekday",
    slotHour: 19,
  },
  {
    id: "svc-grocery-errands",
    ownerEmail: "kagiso.sithole@collective.test",
    title: "Grocery & Errand Running",
    description: "Can't get to the shops? I'll pick up groceries or drop off parcels around campus.",
    category: "errands",
    price: 80,
    availability: "Weekends",
    slotDays: "weekend",
    slotHour: 10,
  },
];

/**
 * Every place a seeded ride uses, each with one name and one point, so the
 * same place is never spelt two ways or two places never share a pin.
 * Real Cape Town / Western Cape locations; coordinates are close enough for
 * the map, the OSRM road route and the ride search radius.
 */
export const seedPlaces = {
  uctUpper: { name: "UCT Upper Campus", lat: -33.957, lng: 18.461 },
  rondebosch: { name: "Rondebosch Main Road", lat: -33.959, lng: 18.473 },
  cbd: { name: "Cape Town CBD", lat: -33.9249, lng: 18.4241 },
  cputBellville: { name: "CPUT Bellville Campus", lat: -33.933, lng: 18.641 },
  claremont: { name: "Claremont", lat: -33.9807, lng: 18.465 },
  stellenbosch: { name: "Stellenbosch University", lat: -33.9328, lng: 18.8644 },
  seaPoint: { name: "Sea Point", lat: -33.915, lng: 18.385 },
  muizenberg: { name: "Muizenberg Beach", lat: -34.1063, lng: 18.4703 },
  waterfront: { name: "V&A Waterfront", lat: -33.9036, lng: 18.4207 },
  observatory: { name: "Observatory", lat: -33.9377, lng: 18.4707 },
  canalWalk: { name: "Canal Walk, Century City", lat: -33.893, lng: 18.511 },
  woodstock: { name: "Woodstock", lat: -33.9285, lng: 18.4472 },
  campsBay: { name: "Camps Bay Beach", lat: -33.9506, lng: 18.3775 },
  // The app's default location (LocationRepository.FALLBACK_LOCATION).
  varsityNewlands: { name: "IIE Varsity College Newlands", lat: -33.9769, lng: 18.4472 },
  airport: { name: "Cape Town International Airport", lat: -33.9715, lng: 18.6021 },
  kirstenbosch: { name: "Kirstenbosch Gardens", lat: -33.9875, lng: 18.4327 },
} as const;

export type SeedPlace = keyof typeof seedPlaces;

export interface SeedRide {
  id: string;
  driverEmail: string;
  from: SeedPlace;
  to: SeedPlace;
  /** One-off trips: days from seeding (negative = already happened). Carpools leave it out. */
  daysFromNow?: number;
  time: string;
  /** Seats in the car for passengers; seats left is this minus the seats taken by bookings. */
  capacity: number;
  price: number;
  isCarpool: boolean;
  /** Carpools: the weekdays it runs ("MON".."SUN"). */
  recurringDays?: string[];
}

export const WEEKDAYS = ["MON", "TUE", "WED", "THU", "FRI"];
export const EVERY_DAY = ["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"];
/** Carpools started running this many days before seeding. */
export const CARPOOL_STARTED_DAYS_AGO = 14;

export const seedRides: SeedRide[] = [
  // ---- Carpools (regular commutes)
  { id: "ride-rondebosch-cbd", driverEmail: "naledi.mokoena@collective.test", from: "rondebosch", to: "cbd", time: "17:30", capacity: 4, price: 40, isCarpool: true, recurringDays: WEEKDAYS },
  { id: "ride-bellville-cbd", driverEmail: "sipho.zulu@collective.test", from: "cputBellville", to: "cbd", time: "16:00", capacity: 3, price: 60, isCarpool: true, recurringDays: ["MON", "WED", "FRI"] },
  { id: "ride-claremont-stellenbosch", driverEmail: "thabo.dlamini@collective.test", from: "claremont", to: "stellenbosch", time: "18:00", capacity: 4, price: 55, isCarpool: true, recurringDays: ["TUE", "THU"] },
  // Runs every day, so there's always an accepted seat "today" for Share trip / SOS.
  { id: "ride-seapoint-uct", driverEmail: "kagiso.sithole@collective.test", from: "seaPoint", to: "uctUpper", time: "07:30", capacity: 3, price: 30, isCarpool: true, recurringDays: EVERY_DAY },
  { id: "ride-muizenberg-claremont", driverEmail: "sipho.zulu@collective.test", from: "muizenberg", to: "claremont", time: "08:00", capacity: 3, price: 45, isCarpool: true, recurringDays: WEEKDAYS },
  { id: "ride-uct-waterfront", driverEmail: "thabo.dlamini@collective.test", from: "uctUpper", to: "waterfront", time: "17:00", capacity: 3, price: 35, isCarpool: true, recurringDays: ["FRI", "SAT"] },
  { id: "ride-stellenbosch-cbd", driverEmail: "kagiso.sithole@collective.test", from: "stellenbosch", to: "cbd", time: "16:30", capacity: 4, price: 70, isCarpool: true, recurringDays: ["MON", "THU"] },

  // ---- One-off trips
  { id: "ride-newlands-muizenberg", driverEmail: "kagiso.sithole@collective.test", from: "varsityNewlands", to: "muizenberg", daysFromNow: 1, time: "13:00", capacity: 3, price: 40, isCarpool: false },
  { id: "ride-woodstock-bellville", driverEmail: "thabo.dlamini@collective.test", from: "woodstock", to: "cputBellville", daysFromNow: 2, time: "07:00", capacity: 3, price: 35, isCarpool: false },
  { id: "ride-bellville-canalwalk", driverEmail: "sipho.zulu@collective.test", from: "cputBellville", to: "canalWalk", daysFromNow: 3, time: "14:00", capacity: 3, price: 30, isCarpool: false },
  { id: "ride-observatory-centurycity", driverEmail: "naledi.mokoena@collective.test", from: "observatory", to: "canalWalk", daysFromNow: 4, time: "15:00", capacity: 2, price: 25, isCarpool: false },
  { id: "ride-rondebosch-kirstenbosch", driverEmail: "naledi.mokoena@collective.test", from: "rondebosch", to: "kirstenbosch", daysFromNow: 5, time: "09:00", capacity: 3, price: 25, isCarpool: false },
  { id: "ride-rondebosch-campsbay", driverEmail: "naledi.mokoena@collective.test", from: "rondebosch", to: "campsBay", daysFromNow: 6, time: "10:00", capacity: 4, price: 50, isCarpool: false },
  // Already happened - it shows under Transaction history -> Past rides.
  { id: "ride-uct-airport-past", driverEmail: "naledi.mokoena@collective.test", from: "uctUpper", to: "airport", daysFromNow: -3, time: "09:00", capacity: 1, price: 90, isCarpool: false },
];

export interface SeedBooking {
  id: string;
  userEmail: string;
  serviceId?: string;
  rideId?: string;
  status: BookingStatus;
  /**
   * When it was booked, in hours before seeding. A booking for a slot
   * that's already past is dated from the slot instead (see plan.ts).
   */
  bookedHoursAgo: number;
  /** When the provider/driver answered it (accepted, declined or completed), in hours before seeding. */
  answeredHoursAgo?: number;
  /**
   * Service bookings: the slot asked for, as days from seeding - positive =
   * the first day on or after that matching the service's days, negative =
   * the last matching day on or before it (a slot already past).
   */
  slotInDays?: number;
  note?: string;
}

export const seedBookings: SeedBooking[] = [
  // ---- Accepted: on the Home plan, with departure reminders.
  { id: "booking-aisha-calculus", userEmail: "aisha.patel@collective.test", serviceId: "svc-calculus-tutoring", status: "Accepted", bookedHoursAgo: 30, answeredHoursAgo: 29, slotInDays: 1, note: "Chapter 4 - integration by parts, please." },
  // A carpool that runs every day: Share trip and SOS show on this booking.
  { id: "booking-aisha-ride-seapoint", userEmail: "aisha.patel@collective.test", rideId: "ride-seapoint-uct", status: "Accepted", bookedHoursAgo: 72, answeredHoursAgo: 70 },
  { id: "booking-lerato-ride-woodstock", userEmail: "lerato.molefe@collective.test", rideId: "ride-woodstock-bellville", status: "Accepted", bookedHoursAgo: 20, answeredHoursAgo: 18 },

  // ---- Pending: each provider/driver has something in "Requests for me".
  { id: "booking-lerato-ride-cbd", userEmail: "lerato.molefe@collective.test", rideId: "ride-rondebosch-cbd", status: "Pending", bookedHoursAgo: 2 },
  { id: "booking-aisha-ride-canalwalk", userEmail: "aisha.patel@collective.test", rideId: "ride-bellville-canalwalk", status: "Pending", bookedHoursAgo: 5 },
  { id: "booking-lerato-poster", userEmail: "lerato.molefe@collective.test", serviceId: "svc-event-poster-design", status: "Pending", bookedHoursAgo: 4, slotInDays: 3, note: "Poster for the Maths Society quiz night, A3." },
  { id: "booking-kagiso-ride-stellenbosch", userEmail: "kagiso.sithole@collective.test", rideId: "ride-claremont-stellenbosch", status: "Pending", bookedHoursAgo: 6 },
  { id: "booking-naledi-errands", userEmail: "naledi.mokoena@collective.test", serviceId: "svc-grocery-errands", status: "Pending", bookedHoursAgo: 3, slotInDays: 4, note: "Groceries from Pick n Pay Rondebosch - list to follow in chat." },
  { id: "booking-thabo-essay", userEmail: "thabo.dlamini@collective.test", serviceId: "svc-essay-editing", status: "Pending", bookedHoursAgo: 8, slotInDays: 2 },

  // ---- Declined
  { id: "booking-sipho-guitar", userEmail: "sipho.zulu@collective.test", serviceId: "svc-guitar-lessons", status: "Declined", bookedHoursAgo: 50, answeredHoursAgo: 48, slotInDays: 1 },

  // ---- Completed (rated in seedRatings, except the last one)
  { id: "booking-kagiso-website", userEmail: "kagiso.sithole@collective.test", serviceId: "svc-portfolio-website", status: "Completed", bookedHoursAgo: 300, slotInDays: -9 },
  { id: "booking-aisha-stats", userEmail: "aisha.patel@collective.test", serviceId: "svc-stats-tutoring", status: "Completed", bookedHoursAgo: 250, slotInDays: -7 },
  { id: "booking-lerato-calculus", userEmail: "lerato.molefe@collective.test", serviceId: "svc-calculus-tutoring", status: "Completed", bookedHoursAgo: 270, slotInDays: -8 },
  { id: "booking-sipho-calculus", userEmail: "sipho.zulu@collective.test", serviceId: "svc-calculus-tutoring", status: "Completed", bookedHoursAgo: 220, slotInDays: -3 },
  { id: "booking-naledi-poster", userEmail: "naledi.mokoena@collective.test", serviceId: "svc-event-poster-design", status: "Completed", bookedHoursAgo: 330, slotInDays: -12 },
  { id: "booking-thabo-poster", userEmail: "thabo.dlamini@collective.test", serviceId: "svc-event-poster-design", status: "Completed", bookedHoursAgo: 190, slotInDays: -5 },
  { id: "booking-naledi-essay", userEmail: "naledi.mokoena@collective.test", serviceId: "svc-essay-editing", status: "Completed", bookedHoursAgo: 310, slotInDays: -10 },
  { id: "booking-aisha-errands", userEmail: "aisha.patel@collective.test", serviceId: "svc-grocery-errands", status: "Completed", bookedHoursAgo: 260, slotInDays: -3 },
  { id: "booking-lerato-guitar", userEmail: "lerato.molefe@collective.test", serviceId: "svc-guitar-lessons", status: "Completed", bookedHoursAgo: 170, slotInDays: -6 },
  // Rides: a one-off trip completes after it ran; a carpool seat after the passenger's last trip.
  { id: "booking-thabo-airport", userEmail: "thabo.dlamini@collective.test", rideId: "ride-uct-airport-past", status: "Completed", bookedHoursAgo: 144 },
  { id: "booking-aisha-ride-bellville", userEmail: "aisha.patel@collective.test", rideId: "ride-bellville-cbd", status: "Completed", bookedHoursAgo: 216, answeredHoursAgo: 100 },
  { id: "booking-kagiso-ride-muizenberg", userEmail: "kagiso.sithole@collective.test", rideId: "ride-muizenberg-claremont", status: "Completed", bookedHoursAgo: 168, answeredHoursAgo: 90 },
  { id: "booking-lerato-ride-seapoint", userEmail: "lerato.molefe@collective.test", rideId: "ride-seapoint-uct", status: "Completed", bookedHoursAgo: 150, answeredHoursAgo: 80 },
  // Completed but not rated yet: Aisha can rate it from her Past tab.
  { id: "booking-aisha-guitar", userEmail: "aisha.patel@collective.test", serviceId: "svc-guitar-lessons", status: "Completed", bookedHoursAgo: 120, slotInDays: -1 },
];

export interface SeedRating {
  /** = the completed booking it rates; the rater is its booker, the target its provider/driver. */
  bookingId: string;
  stars: number;
  comment: string;
}

export const seedRatings: SeedRating[] = [
  { bookingId: "booking-kagiso-website", stars: 5, comment: "Thabo built my portfolio in a weekend and walked me through updating it. Highly recommend." },
  { bookingId: "booking-lerato-guitar", stars: 4, comment: "Fun first lesson - I can play three chords now. Ran a little late." },
  { bookingId: "booking-aisha-stats", stars: 5, comment: "Lerato explains regression better than my lecturer. Patient and well prepared." },
  { bookingId: "booking-naledi-essay", stars: 5, comment: "Caught every referencing mistake and explained why. My mark went up." },
  { bookingId: "booking-thabo-airport", stars: 4, comment: "On time and a smooth drive to the airport. Car was clean." },
  { bookingId: "booking-lerato-calculus", stars: 5, comment: "Integration finally makes sense. Brought extra practice problems too." },
  { bookingId: "booking-sipho-calculus", stars: 5, comment: "Clear, calm and well organised - worth every rand." },
  { bookingId: "booking-naledi-poster", stars: 5, comment: "Our society poster looked professional and was ready a day early." },
  { bookingId: "booking-thabo-poster", stars: 5, comment: "Great eye for design, and quick to make the changes I asked for." },
  { bookingId: "booking-aisha-ride-bellville", stars: 4, comment: "Reliable every Monday, Wednesday and Friday. Good music too." },
  { bookingId: "booking-kagiso-ride-muizenberg", stars: 5, comment: "Never late once. Safe driver." },
  { bookingId: "booking-aisha-errands", stars: 4, comment: "Got everything on my list, one item swapped for a similar brand." },
  { bookingId: "booking-lerato-ride-seapoint", stars: 4, comment: "Friendly and on time - the pickup spot was easy to find." },
];

export interface SeedMessage {
  id: string;
  senderEmail: string;
  receiverEmail: string;
  message: string;
  read: boolean;
  /** Minutes before seeding - each comes after the booking it talks about. */
  minutesAgo: number;
}

export const seedMessages: SeedMessage[] = [
  {
    // Before Thabo's essay booking (8 h ago).
    id: "msg-thabo-lerato-1",
    senderEmail: "thabo.dlamini@collective.test",
    receiverEmail: "lerato.molefe@collective.test",
    message: "Hi Lerato, could you look at my essay this week? It's about 2000 words.",
    read: true,
    minutesAgo: 9 * 60,
  },
  {
    id: "msg-lerato-thabo-1",
    senderEmail: "lerato.molefe@collective.test",
    receiverEmail: "thabo.dlamini@collective.test",
    message: "Sure - book a weekday afternoon slot and send it through.",
    read: true,
    minutesAgo: 8 * 60 + 30,
  },
  {
    // Before Aisha's calculus booking (30 h ago).
    id: "msg-aisha-naledi-1",
    senderEmail: "aisha.patel@collective.test",
    receiverEmail: "naledi.mokoena@collective.test",
    message: "Hi! Do you still have a calculus slot this week?",
    read: true,
    minutesAgo: 31 * 60,
  },
  {
    // After Naledi accepted it (29 h ago).
    id: "msg-naledi-aisha-1",
    senderEmail: "naledi.mokoena@collective.test",
    receiverEmail: "aisha.patel@collective.test",
    message: "Yes - I've accepted your booking for 18:00. Bring the chapter 4 problems.",
    read: false,
    minutesAgo: 28 * 60,
  },
  {
    // After Lerato's seat request (2 h ago).
    id: "msg-lerato-naledi-1",
    senderEmail: "lerato.molefe@collective.test",
    receiverEmail: "naledi.mokoena@collective.test",
    message: "I've just requested a seat on your CBD carpool - does Wednesday work?",
    read: false,
    minutesAgo: 100,
  },
  {
    // Aisha's accepted Sea Point seat.
    id: "msg-kagiso-aisha-1",
    senderEmail: "kagiso.sithole@collective.test",
    receiverEmail: "aisha.patel@collective.test",
    message: "Hi Aisha, I'll be at the Sea Point pickup at 07:25 - grey Suzuki Swift.",
    read: false,
    minutesAgo: 30,
  },
];
