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

describe("Messages API", () => {
  const app = createApp();

  it("rejects sending a message with missing fields", async () => {
    const res = await request(app)
      .post("/api/messages")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ message: "Hey!" }); // missing receiverId

    expect(res.status).toBe(400);
  });

  it("sends a message and both participants can read the thread", async () => {
    const sendRes = await request(app)
      .post("/api/messages")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ receiverId: "bob", message: "Hey! Wanna make a trade?" });

    expect(sendRes.status).toBe(201);

    const threadRes = await request(app)
      .get("/api/messages?with=bob")
      .set("Authorization", "Bearer valid-token-alice");

    expect(threadRes.status).toBe(200);
    expect(threadRes.body.messages.length).toBe(1);
    expect(threadRes.body.messages[0].message).toBe("Hey! Wanna make a trade?");
  });

  it("requires the 'with' query param", async () => {
    const res = await request(app)
      .get("/api/messages")
      .set("Authorization", "Bearer valid-token-alice");

    expect(res.status).toBe(400);
  });
});
