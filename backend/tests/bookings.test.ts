import request from "supertest";
import { FakeFirestore, createFakeAuth } from "./mocks/firebaseMock";

const fakeDb = new FakeFirestore();
const fakeAuth = createFakeAuth({
  "valid-token-student": { uid: "student1", email: "student1@students.example.ac.za" },
});

jest.mock("../src/config/firebase", () => ({
  getFirestore: () => fakeDb,
  getAuth: () => fakeAuth,
  getMessaging: () => ({ sendEachForMulticast: jest.fn() }),
}));

// eslint-disable-next-line import/first
import { createApp } from "../src/app";

describe("Bookings API", () => {
  const app = createApp();

  it("rejects a booking without a serviceId or rideId", async () => {
    const res = await request(app)
      .post("/api/bookings")
      .set("Authorization", "Bearer valid-token-student")
      .send({ price: 50 });

    expect(res.status).toBe(400);
  });

  it("creates a booking with a Pending status by default", async () => {
    const res = await request(app)
      .post("/api/bookings")
      .set("Authorization", "Bearer valid-token-student")
      .send({ serviceId: "service123", price: 100 });

    expect(res.status).toBe(201);
    expect(res.body.booking.status).toBe("Pending");
    expect(res.body.booking.userId).toBe("student1");
  });

  it("rejects an invalid status transition", async () => {
    const createRes = await request(app)
      .post("/api/bookings")
      .set("Authorization", "Bearer valid-token-student")
      .send({ serviceId: "service456", price: 50 });

    const bookingId = createRes.body.booking.bookingId;

    const updateRes = await request(app)
      .put(`/api/bookings/${bookingId}`)
      .set("Authorization", "Bearer valid-token-student")
      .send({ status: "NotARealStatus" });

    expect(updateRes.status).toBe(400);
  });
});
