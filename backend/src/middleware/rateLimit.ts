import { NextFunction, Response } from "express";
import { AuthenticatedRequest } from "./auth";
import { ApiError } from "./errorHandler";

/**
 * Fixed-window limit per signed-in user (or per IP before sign-in). Kept in
 * memory, which is enough for one small instance; it stops one account from
 * flooding the endpoint or burning the project's free Firestore quota.
 */
export function rateLimit(maxRequests: number, windowMs: number) {
  const windows = new Map<string, { start: number; count: number }>();

  return (req: AuthenticatedRequest, _res: Response, next: NextFunction): void => {
    const key = req.uid ?? req.ip ?? "unknown";
    const now = Date.now();
    const window = windows.get(key);

    if (!window || now - window.start >= windowMs) {
      windows.set(key, { start: now, count: 1 });
      if (windows.size > 10_000) {
        for (const [k, w] of windows) if (now - w.start >= windowMs) windows.delete(k);
      }
      next();
      return;
    }

    window.count += 1;
    if (window.count > maxRequests) {
      next(new ApiError(429, "Too many requests - try again shortly"));
      return;
    }
    next();
  };
}
