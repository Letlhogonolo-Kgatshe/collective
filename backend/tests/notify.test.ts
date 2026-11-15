import request from "supertest";
import { FakeFirestore, createFakeAuth } from "./mocks/firebaseMock";

const fakeDb = new FakeFirestore();
const fakeAuth = createFakeAuth({
  "token-aisha": { uid: "aisha", email: "aisha@collective.test" },
  "token-thabo": { uid: "thabo", email: "thabo@collective.test" },
});
const sendEachForMulticast = jest.fn();

jest.mock("../src/config/firebase", () => ({
  getFirestore: () => fakeDb,
  getAuth: () => fakeAuth,
  getMessaging: () => ({ sendEachForMulticast }),
}));

// eslint-disable-next-line import/first
import { createApp } from "../src/app";

const ok = (count: number) => ({
  successCount: count,
  failureCount: 0,
  responses: Array.from({ length: count }, () => ({ success: true })),
});

describe("POST /api/notify (FCM push)", () => {
  const app = createApp();

  beforeAll(() => {
    fakeDb.collection("users").doc("aisha").set({ firstName: "Aisha", lastName: "Patel", fcmTokens: ["aisha-phone"] });
    fakeDb.collection("users").doc("thabo").set({ firstName: "Thabo", lastName: "Nkosi", fcmTokens: ["thabo-phone", "old-phone"] });
    fakeDb.collection("services").doc("svc1").set({ userId: "thabo", title: "Calculus tutoring" });
    fakeDb.collection("bookings").doc("b1").set({ userId: "aisha", providerId: "thabo", serviceId: "svc1", status: "Pending" });
    fakeDb.collection("bookings").doc("b2").set({ userId: "aisha", providerId: "thabo", serviceId: "svc1", status: "Accepted" });
    fakeDb.collection("messages").doc("m1").set({ senderId: "aisha", receiverId: "thabo", message: "Hi! Still on for 3pm?" });
    fakeDb.collection("ratings").doc("b3").set({ raterId: "aisha", targetId: "thabo", stars: 5, comment: "Great tutor" });
  });

  beforeEach(() => sendEachForMulticast.mockReset());

  const post = (token: string, body: object) =>
    request(app).post("/api/notify").set("Authorization", `Bearer ${token}`).send(body);

  it("needs a signed-in user", async () => {
    const res = await request(app).post("/api/notify").send({ type: "message", id: "m1" });
    expect(res.status).toBe(401);
  });

  it("rejects an unknown type or a malformed id", async () => {
    expect((await post("token-aisha", { type: "anything", id: "m1" })).status).toBe(400);
    expect((await post("token-aisha", { type: "message", id: "../users/x" })).status).toBe(400);
    expect((await post("token-aisha", { type: "message" })).status).toBe(400);
  });

  it("tells the provider about a new booking request, with the booker's name and listing", async () => {
    sendEachForMulticast.mockResolvedValue(ok(2));
    const res = await post("token-aisha", { type: "booking_request", id: "b1" });

    expect(res.status).toBe(200);
    expect(res.body.sent).toBe(2);
    const payload = sendEachForMulticast.mock.calls[0][0];
    expect(payload.tokens).toEqual(["thabo-phone", "old-phone"]);
    expect(payload.data).toMatchObject({
      type: "booking_request",
      id: "b1",
      recipient: "thabo",
      name: "Aisha Patel",
      title: "Calculus tutoring",
    });
    expect(payload.android.priority).toBe("high");
  });

  it("sends each event only once, however often the app retries", async () => {
    sendEachForMulticast.mockResolvedValue(ok(2));
    const res = await post("token-aisha", { type: "booking_request", id: "b1" });

    expect(res.status).toBe(200);
    expect(res.body.reason).toBe("already sent");
    expect(sendEachForMulticast).not.toHaveBeenCalled();
  });

  it("refuses to notify about someone else's booking or message", async () => {
    expect((await post("token-thabo", { type: "booking_request", id: "b1" })).status).toBe(403);
    expect((await post("token-thabo", { type: "message", id: "m1" })).status).toBe(403);
    expect((await post("token-aisha", { type: "booking_update", id: "b2" })).status).toBe(403);
    expect(sendEachForMulticast).not.toHaveBeenCalled();
  });

  it("answers 404 while the document hasn't reached the server yet (the app retries)", async () => {
    expect((await post("token-aisha", { type: "message", id: "not-synced-yet" })).status).toBe(404);
  });

  it("tells the booker their booking was accepted", async () => {
    sendEachForMulticast.mockResolvedValue(ok(1));
    const res = await post("token-thabo", { type: "booking_update", id: "b2" });

    expect(res.status).toBe(200);
    expect(sendEachForMulticast.mock.calls[0][0].data).toMatchObject({ recipient: "aisha", status: "Accepted", name: "Thabo Nkosi" });
  });

  it("refuses an update for a booking that is still pending", async () => {
    expect((await post("token-thabo", { type: "booking_update", id: "b1" })).status).toBe(409);
  });

  it("sends a message preview and drops tokens the phone no longer has", async () => {
    sendEachForMulticast.mockResolvedValue({
      successCount: 1,
      failureCount: 1,
      responses: [
        { success: true },
        { success: false, error: { code: "messaging/registration-token-not-registered" } },
      ],
    });
    const res = await post("token-aisha", { type: "message", id: "m1" });

    expect(res.status).toBe(200);
    expect(sendEachForMulticast.mock.calls[0][0].data).toMatchObject({ senderId: "aisha", text: "Hi! Still on for 3pm?" });
    const thabo = await fakeDb.collection("users").doc("thabo").get();
    expect(thabo.data().fcmTokens).toEqual(["thabo-phone"]);
  });

  it("tells the provider about a new review", async () => {
    sendEachForMulticast.mockResolvedValue(ok(1));
    const res = await post("token-aisha", { type: "review", id: "b3" });

    expect(res.status).toBe(200);
    expect(sendEachForMulticast.mock.calls[0][0].data).toMatchObject({ stars: "5", comment: "Great tutor", targetName: "Thabo Nkosi" });
  });

  it("lets a failed send be retried", async () => {
    fakeDb.collection("messages").doc("m2").set({ senderId: "thabo", receiverId: "aisha", message: "Yes!" });
    sendEachForMulticast.mockRejectedValueOnce(new Error("FCM unavailable"));
    const failed = await post("token-thabo", { type: "message", id: "m2" });
    expect(failed.status).toBe(500);
    expect(failed.body.error).toBe("Internal server error");

    sendEachForMulticast.mockResolvedValue(ok(1));
    expect((await post("token-thabo", { type: "message", id: "m2" })).body.sent).toBe(1);
  });

  it("skips quietly when the other person has no phone registered", async () => {
    fakeDb.collection("users").doc("noone").set({ firstName: "No", fcmTokens: [] });
    fakeDb.collection("messages").doc("m3").set({ senderId: "aisha", receiverId: "noone", message: "Hello" });
    const res = await post("token-aisha", { type: "message", id: "m3" });

    expect(res.status).toBe(200);
    expect(res.body.reason).toBe("no devices");
    expect(sendEachForMulticast).not.toHaveBeenCalled();
  });
});

describe("API hardening", () => {
  const app = createApp();

  it("answers malformed JSON with 400, not a 500", async () => {
    const res = await request(app)
      .post("/api/notify")
      .set("Authorization", "Bearer token-aisha")
      .set("Content-Type", "application/json")
      .send("{not json");
    expect(res.status).toBe(400);
    expect(res.body.error).toBe("Bad request");
  });

  it("refuses an oversized body with 413", async () => {
    const res = await request(app)
      .post("/api/notify")
      .set("Authorization", "Bearer token-aisha")
      .send({ type: "message", id: "m1", padding: "x".repeat(20_000) });
    expect(res.status).toBe(413);
  });

  it("rate-limits one account", async () => {
    sendEachForMulticast.mockResolvedValue(ok(1));
    let last = 0;
    for (let i = 0; i < 31; i++) {
      last = (await request(app).post("/api/notify").set("Authorization", "Bearer token-thabo").send({ type: "message", id: "m2" })).status;
    }
    expect(last).toBe(429);
  });
});
