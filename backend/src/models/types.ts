/**
 * Shared TypeScript types mirroring the Firestore collections defined in
 * the Part 1 Planning & Design document (User, Services, Ride, Booking,
 * Message).
 */

export interface UserProfile {
  userId: string; // Firebase Auth UID
  firstName: string;
  lastName: string;
  university: string;
  email: string;
  phoneNumber: string;
  rating: number;
  ratingCount: number; // how many individual ratings make up `rating` (running average)
  points: number; // gamification points
  badges: string[]; // gamification badges unlocked
  transportRole: "driver" | "passenger" | "both";
  skills: string[];
  fcmTokens: string[]; // device tokens for push notifications
  createdAt: FirebaseFirestore.Timestamp | FirebaseFirestore.FieldValue;
  updatedAt: FirebaseFirestore.Timestamp | FirebaseFirestore.FieldValue;
}

export type ServiceCategory =
  | "academic"
  | "tech"
  | "creative"
  | "errands"
  | "other";

export interface Service {
  serviceId: string;
  userId: string;
  title: string;
  description: string;
  category: ServiceCategory;
  price: number;
  availability: string;
  createdAt: FirebaseFirestore.Timestamp | FirebaseFirestore.FieldValue;
  updatedAt: FirebaseFirestore.Timestamp | FirebaseFirestore.FieldValue;
}

export interface Ride {
  rideId: string;
  driverId: string;
  pickupLocation: string;
  pickupLat?: number;
  pickupLng?: number;
  destination: string;
  destinationLat?: number;
  destinationLng?: number;
  date: string; // ISO date
  time: string; // HH:mm
  availableSeats: number;
  price: number;
  isCarpool: boolean;
  createdAt: FirebaseFirestore.Timestamp | FirebaseFirestore.FieldValue;
  updatedAt: FirebaseFirestore.Timestamp | FirebaseFirestore.FieldValue;
}

export type BookingStatus = "Pending" | "Accepted" | "Declined" | "Completed";

export interface Booking {
  bookingId: string;
  userId: string; // student making the booking
  serviceId?: string; // booked service (mutually exclusive with rideId)
  rideId?: string; // booked ride
  status: BookingStatus;
  price: number;
  createdAt: FirebaseFirestore.Timestamp | FirebaseFirestore.FieldValue;
  updatedAt: FirebaseFirestore.Timestamp | FirebaseFirestore.FieldValue;
}

export interface Message {
  messageId: string;
  senderId: string;
  receiverId: string;
  message: string;
  timestamp: FirebaseFirestore.Timestamp | FirebaseFirestore.FieldValue;
  read: boolean;
}
