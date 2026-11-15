import { NextFunction, Response } from "express";
import { AuthenticatedRequest } from "./auth";
import { ApiError } from "./errorHandler";

/**
 * Admin accounts are configured by email in the ADMIN_EMAILS env var
 * (comma-separated) rather than stored on the user document, so promoting or
 * demoting an admin never means a data migration. With ADMIN_EMAILS unset,
 * nobody is an admin and admin-only routes are closed to everyone.
 */
export function adminEmails(): string[] {
  return (process.env.ADMIN_EMAILS ?? "")
    .split(",")
    .map((email) => email.trim().toLowerCase())
    .filter((email) => email.length > 0);
}

export function isAdminEmail(email: string | undefined): boolean {
  if (!email) return false;
  return adminEmails().includes(email.toLowerCase());
}

/** Gate for admin-only routes. Must run after requireAuth, which sets req.userEmail. */
export function requireAdmin(
  req: AuthenticatedRequest,
  _res: Response,
  next: NextFunction
): void {
  if (!isAdminEmail(req.userEmail)) {
    next(new ApiError(403, "Administrator access required"));
    return;
  }
  next();
}
