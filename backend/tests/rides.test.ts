import request from "supertest";
import { FakeFirestore, createFakeAuth } from "./mocks/firebaseMock";

const fakeDb = new FakeFirestore();
const fakeAuth = createFakeAuth({
  "valid-token-driver": { uid: "driver1", email: "driver1@students.example.ac.za" },
  "valid-token-passenger": { uid: "passenger1", email: "passenger1@students.example.ac.za" },
});

jest.mock("../src/config/firebase", () => ({
  getFirestore: () => fakeDb,
  getAuth: () => fakeAuth,
  getMessaging: () => ({ sendEachForMulticast: jest.fn() }),
}));

// eslint-disable-next-line import/first
import { createApp } from "../src/app";

describe("Rides API", () => {
  const app = createApp();

  it("creates a ride offer", async () => {
    const res = await request(app)
      .post("/api/rides")
      .set("Authorization", "Bearer valid-token-driver")
      .send({
        pickupLocation: "Pretoria CBD",
        destination: "UP Hatfield Campus",
        date: "2026-09-10",
        time: "07:30",
        availableSeats: 3,
        price: 30,
        isCarpool: true,
      });

    expect(res.status).toBe(201);
    expect(res.body.ride.driverId).toBe("driver1");
    expect(res.body.ride.availableSeats).toBe(3);
  });

  it("lists carpool rides only when carpool=true", async () => {
    const res = await request(app)
      .get("/api/rides?carpool=true")
      .set("Authorization", "Bearer valid-token-passenger");

    expect(res.status).toBe(200);
    expect(res.body.rides.every((r: { isCarpool: boolean }) => r.isCarpool)).toBe(true);
  });

  it("prevents a non-owner from deleting a ride", async () => {
    const createRes = await request(app)
      .post("/api/rides")
      .set("Authorization", "Bearer valid-token-driver")
      .send({
        pickupLocation: "Hatfield",
        destination: "Menlyn",
        date: "2026-09-11",
        time: "16:00",
        availableSeats: 2,
        price: 20,
        isCarpool: false,
      });

    const rideId = createRes.body.ride.rideId;

    const deleteRes = await request(app)
      .delete(`/api/rides/${rideId}`)
      .set("Authorization", "Bearer valid-token-passenger");

    expect(deleteRes.status).toBe(403);
  });
});
