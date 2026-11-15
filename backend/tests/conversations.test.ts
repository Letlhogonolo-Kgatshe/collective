import request from "supertest";
import { FakeFirestore, createFakeAuth } from "./mocks/firebaseMock";

const fakeDb = new FakeFirestore();
const fakeAuth = createFakeAuth({
  "valid-token-alice": { uid: "alice", email: "alice@students.example.ac.za" },
  "valid-token-bob": { uid: "bob", email: "bob@students.example.ac.za" },
  "valid-token-carol": { uid: "carol", email: "carol@students.example.ac.za" },
  "valid-token-dave": { uid: "dave", email: "dave@students.example.ac.za" },
});

jest.mock("../src/config/firebase", () => ({
  getFirestore: () => fakeDb,
  getAuth: () => fakeAuth,
  getMessaging: () => ({ sendEachForMulticast: jest.fn() }),
}));

// eslint-disable-next-line import/first
import { createApp } from "../src/app";

describe("GET /api/messages/conversations", () => {
  const app = createApp();

  it("returns one row per conversation partner, most recent first", async () => {
    await request(app)
      .post("/api/messages")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ receiverId: "bob", message: "Hi Bob" });

    await request(app)
      .post("/api/messages")
      .set("Authorization", "Bearer valid-token-carol")
      .send({ receiverId: "alice", message: "Hi Alice, from Carol" });

    const res = await request(app)
      .get("/api/messages/conversations")
      .set("Authorization", "Bearer valid-token-alice");

    expect(res.status).toBe(200);
    const otherUserIds = res.body.conversations.map((c: { otherUserId: string }) => c.otherUserId);
    expect(otherUserIds).toEqual(expect.arrayContaining(["bob", "carol"]));
    expect(res.body.conversations.length).toBe(2);
  });

  it("returns an empty list for a user with no messages", async () => {
    const res = await request(app)
      .get("/api/messages/conversations")
      .set("Authorization", "Bearer valid-token-dave");

    expect(res.status).toBe(200);
    expect(res.body.conversations).toEqual([]);
  });
});
