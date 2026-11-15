import request from "supertest";
import { FakeFirestore, createFakeAuth } from "./mocks/firebaseMock";

const fakeDb = new FakeFirestore();
const fakeAuth = createFakeAuth({
  "valid-token-alice": { uid: "alice", email: "alice@students.example.ac.za" },
  "valid-token-bob": { uid: "bob", email: "bob@students.example.ac.za" },
});

jest.mock("../src/config/firebase", () => ({
  getFirestore: () => fakeDb,
  getAuth: () => fakeAuth,
  getMessaging: () => ({ sendEachForMulticast: jest.fn() }),
}));

// eslint-disable-next-line import/first
import { createApp } from "../src/app";

describe("POST /api/users/:id/rate (custom feature: driver/provider ratings)", () => {
  const app = createApp();

  beforeAll(async () => {
    await request(app)
      .post("/api/auth/register")
      .set("Authorization", "Bearer valid-token-bob")
      .send({ firstName: "Bob", lastName: "Driver", university: "UP", phoneNumber: "0821111111" });
  });

  it("rejects rating yourself", async () => {
    const res = await request(app)
      .post("/api/users/bob/rate")
      .set("Authorization", "Bearer valid-token-bob")
      .send({ rating: 5 });

    expect(res.status).toBe(400);
  });

  it("rejects an out-of-range rating", async () => {
    const res = await request(app)
      .post("/api/users/bob/rate")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ rating: 7 });

    expect(res.status).toBe(400);
  });

  it("sets the initial rating on first submission", async () => {
    const res = await request(app)
      .post("/api/users/bob/rate")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ rating: 4 });

    expect(res.status).toBe(200);
    expect(res.body.user.rating).toBe(4);
    expect(res.body.user.ratingCount).toBe(1);
  });

  it("computes a running average across multiple ratings", async () => {
    const res = await request(app)
      .post("/api/users/bob/rate")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ rating: 2 });

    expect(res.status).toBe(200);
    expect(res.body.user.rating).toBe(3); // (4 + 2) / 2
    expect(res.body.user.ratingCount).toBe(2);
  });
});
