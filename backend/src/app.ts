import cors from "cors";
import express, { Express, Request, Response } from "express";
import helmet from "helmet";
import morgan from "morgan";
import authRoutes from "./routes/auth.routes";
import bookingsRoutes from "./routes/bookings.routes";
import messagesRoutes from "./routes/messages.routes";
import notifyRoutes from "./routes/notify.routes";
import ridesRoutes from "./routes/rides.routes";
import servicesRoutes from "./routes/services.routes";
import usersRoutes from "./routes/users.routes";
import { errorHandler, notFoundHandler } from "./middleware/errorHandler";
import { serializeTimestamps } from "./middleware/serializeTimestamps";

/**
 * Builds the Express app without starting it - kept separate from
 * index.ts (the listener) so Jest/Supertest can import and exercise the
 * app in-process without opening a real network port.
 *
 * The app reads and writes Firestore directly (guarded by firestore.rules),
 * so a deployed API only serves /health and /api/notify. The Part 1 REST
 * endpoints use the Admin SDK, which bypasses the security rules, so they are
 * only mounted when ENABLE_LEGACY_ROUTES=true (tests and local development).
 */
export function createApp(): Express {
  const app = express();

  const allowedOrigins = (process.env.CORS_ORIGINS ?? "*").split(",");
  app.use(helmet());
  app.use(cors({ origin: allowedOrigins }));
  app.use(express.json({ limit: "16kb" }));
  app.use(serializeTimestamps);
  if (process.env.NODE_ENV !== "test") {
    app.use(morgan("combined"));
  }

  app.get("/health", (_req: Request, res: Response) => {
    res.status(200).json({ status: "ok", service: "collective-api", timestamp: new Date().toISOString() });
  });

  app.use("/api/notify", notifyRoutes);

  if (process.env.ENABLE_LEGACY_ROUTES === "true") {
    app.use("/api/auth", authRoutes);
    app.use("/api/users", usersRoutes);
    app.use("/api/services", servicesRoutes);
    app.use("/api/rides", ridesRoutes);
    app.use("/api/bookings", bookingsRoutes);
    app.use("/api/messages", messagesRoutes);
  }

  app.use(notFoundHandler);
  app.use(errorHandler);

  return app;
}
