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

describe("POST /api/users/:id/award (gamification)", () => {
  const app = createApp();

  beforeAll(async () => {
    await request(app)
      .post("/api/auth/register")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ firstName: "Alice", lastName: "Smith", university: "UP", phoneNumber: "0820000000" });
  });

  it("rejects awarding points to someone else's account", async () => {
    const res = await request(app)
      .post("/api/users/alice/award")
      .set("Authorization", "Bearer valid-token-bob")
      .send({ pointsDelta: 100 });

    expect(res.status).toBe(403);
  });

  it("rejects an empty award payload", async () => {
    const res = await request(app)
      .post("/api/users/alice/award")
      .set("Authorization", "Bearer valid-token-alice")
      .send({});

    expect(res.status).toBe(400);
  });

  it("increments points and unlocks a badge", async () => {
    const res = await request(app)
      .post("/api/users/alice/award")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ pointsDelta: 15, badge: "first_trade" });

    expect(res.status).toBe(200);
    expect(res.body.user.points).toBe(15);
    expect(res.body.user.badges).toContain("first_trade");
  });

  it("accumulates points across multiple awards and does not duplicate badges", async () => {
    await request(app)
      .post("/api/users/alice/award")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ pointsDelta: 10, badge: "first_trade" });

    const res = await request(app)
      .post("/api/users/alice/award")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ pointsDelta: 25 });

    expect(res.status).toBe(200);
    expect(res.body.user.points).toBe(50); // 15 + 10 + 25
    expect(res.body.user.badges.filter((b: string) => b === "first_trade").length).toBe(1);
  });
});
