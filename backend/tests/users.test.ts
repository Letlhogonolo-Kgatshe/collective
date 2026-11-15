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

describe("Users API", () => {
  const app = createApp();

  beforeAll(async () => {
    await request(app)
      .post("/api/auth/register")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ firstName: "Alice", lastName: "Smith", university: "UP", phoneNumber: "0820000000" });
  });

  it("returns 404 for a user that does not exist", async () => {
    const res = await request(app)
      .get("/api/users/does-not-exist")
      .set("Authorization", "Bearer valid-token-alice");

    expect(res.status).toBe(404);
  });

  it("fetches an existing user profile", async () => {
    const res = await request(app)
      .get("/api/users/alice")
      .set("Authorization", "Bearer valid-token-alice");

    expect(res.status).toBe(200);
    expect(res.body.user.firstName).toBe("Alice");
  });

  it("prevents a user from updating someone else's profile", async () => {
    const res = await request(app)
      .put("/api/users/alice")
      .set("Authorization", "Bearer valid-token-bob")
      .send({ firstName: "Hacked" });

    expect(res.status).toBe(403);
  });

  it("allows a user to update their own profile", async () => {
    const res = await request(app)
      .put("/api/users/alice")
      .set("Authorization", "Bearer valid-token-alice")
      .send({ phoneNumber: "0831111111" });

    expect(res.status).toBe(200);
    expect(res.body.user.phoneNumber).toBe("0831111111");
  });
});
