import { NextFunction, Request, Response } from "express";
import * as admin from "firebase-admin";

/**
 * Firestore `Timestamp` values serialise to `{_seconds, _nanoseconds}` by
 * default, which leaks Firestore's internal representation into the API and
 * can't be parsed by clients that model these fields as a plain number (the
 * Android app's `Message.timestamp: Long`, for example, fails outright).
 *
 * This walks every response body and replaces Timestamps with epoch millis,
 * so `timestamp`/`createdAt`/`updatedAt` are always plain numbers over the
 * wire regardless of which controller produced them.
 */
export function toEpochMillis(value: unknown): unknown {
  if (value instanceof admin.firestore.Timestamp) {
    return value.toMillis();
  }
  if (Array.isArray(value)) {
    return value.map(toEpochMillis);
  }
  if (value !== null && typeof value === "object") {
    const converted: Record<string, unknown> = {};
    for (const [key, nested] of Object.entries(value)) {
      converted[key] = toEpochMillis(nested);
    }
    return converted;
  }
  return value;
}

export function serializeTimestamps(_req: Request, res: Response, next: NextFunction): void {
  const sendJson = res.json.bind(res);
  res.json = (body: unknown) => sendJson(toEpochMillis(body));
  next();
}
