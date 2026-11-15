import request from "supertest";
import { FakeFirestore, createFakeAuth } from "./mocks/firebaseMock";

const fakeDb = new FakeFirestore();
const fakeAuth = createFakeAuth({
  "valid-token-new-user": { uid: "newUser1", email: "newuser@students.example.ac.za" },
});

jest.mock("../src/config/firebase", () => ({
  getFirestore: () => fakeDb,
  getAuth: () => fakeAuth,
  getMessaging: () => ({ sendEachForMulticast: jest.fn() }),
}));

// eslint-disable-next-line import/first
import { createApp } from "../src/app";

describe("Auth API", () => {
  const app = createApp();

  it("rejects register/login without a bearer token", async () => {
    const res = await request(app).post("/api/auth/register").send({});
    expect(res.status).toBe(401);
  });

  it("creates a Firestore profile on first register call", async () => {
    const res = await request(app)
      .post("/api/auth/register")
      .set("Authorization", "Bearer valid-token-new-user")
      .send({ firstName: "Tlhogi", lastName: "Kgatshe", university: "University of Pretoria", phoneNumber: "0821234567" });

    expect(res.status).toBe(201);
    expect(res.body.user.userId).toBe("newUser1");
    expect(res.body.user.points).toBe(0);
    expect(res.body.user.badges).toEqual([]);
  });

  it("is idempotent - calling register twice does not duplicate the profile", async () => {
    const res = await request(app)
      .post("/api/auth/register")
      .set("Authorization", "Bearer valid-token-new-user")
      .send({ firstName: "Tlhogi" });

    expect(res.status).toBe(200);
    expect(res.body.message).toBe("User already registered");
  });

  it("login returns the existing profile", async () => {
    const res = await request(app)
      .post("/api/auth/login")
      .set("Authorization", "Bearer valid-token-new-user");

    expect(res.status).toBe(200);
    expect(res.body.user.userId).toBe("newUser1");
  });
});
