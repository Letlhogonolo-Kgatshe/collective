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

describe("Services API", () => {
  const app = createApp();

  it("rejects requests without an Authorization header", async () => {
    const res = await request(app).get("/api/services");
    expect(res.status).toBe(401);
  });

  it("creates a service for an authenticated user", async () => {
    const res = await request(app)
      .post("/api/services")
      .set("Authorization", "Bearer valid-token-alice")
      .send({
        title: "Python & Java Tutoring",
        description: "3rd year CS student, help with assignments",
        category: "academic",
        price: 100,
        availability: "Weekday evenings",
      });

    expect(res.status).toBe(201);
    expect(res.body.service.title).toBe("Python & Java Tutoring");
    expect(res.body.service.userId).toBe("alice");
  });

  it("lists services and supports category filtering", async () => {
    const listRes = await request(app)
      .get("/api/services?category=academic")
      .set("Authorization", "Bearer valid-token-alice");

    expect(listRes.status).toBe(200);
    expect(Array.isArray(listRes.body.services)).toBe(true);
    expect(listRes.body.services.length).toBeGreaterThan(0);
  });

  it("prevents a user from editing someone else's service", async () => {
    const createRes = await request(app)
      .post("/api/services")
      .set("Authorization", "Bearer valid-token-alice")
      .send({
        title: "Graphic Design",
        description: "Logos and posters",
        category: "creative",
        price: 80,
        availability: "Weekends",
      });

    const serviceId = createRes.body.service.serviceId;

    const editRes = await request(app)
      .put(`/api/services/${serviceId}`)
      .set("Authorization", "Bearer valid-token-bob")
      .send({ price: 999 });

    expect(editRes.status).toBe(403);
  });

  it("rejects service creation with missing required fields", async () => {
    const res = await request(app)
      .post("/api/services")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ title: "Incomplete service" });

    expect(res.status).toBe(400);
    expect(res.body.error).toMatch(/Missing required field/);
  });
});
