import request from "supertest";
import { createApp } from "../src/app";

describe("GET /health", () => {
  it("returns 200 and a status payload", async () => {
    const app = createApp();
    const res = await request(app).get("/health");

    expect(res.status).toBe(200);
    expect(res.body.status).toBe("ok");
    expect(res.body.service).toBe("collective-api");
  });
});

describe("Unknown route", () => {
  it("returns 404 via the notFoundHandler", async () => {
    const app = createApp();
    const res = await request(app).get("/this-route-does-not-exist");
    expect(res.status).toBe(404);
  });
});

describe("Part 1 REST endpoints", () => {
  it("are not served unless ENABLE_LEGACY_ROUTES=true", async () => {
    const previous = process.env.ENABLE_LEGACY_ROUTES;
    delete process.env.ENABLE_LEGACY_ROUTES;
    try {
      const res = await request(createApp()).get("/api/users/anyone");
      expect(res.status).toBe(404);
    } finally {
      process.env.ENABLE_LEGACY_ROUTES = previous;
    }
  });
});
