import { NextFunction, Request, Response } from "express";
import { getAuth } from "../config/firebase";
import { ApiError } from "./errorHandler";

export interface AuthenticatedRequest extends Request {
  uid?: string;
  userEmail?: string;
}

/**
 * Verifies the Firebase ID token sent by the Android client in the
 * Authorization: Bearer <idToken> header. The Android app signs the user
 * in via the Firebase Auth SDK (email/password or Google SSO) and attaches
 * the resulting ID token to every request made to this REST API - the API
 * itself never handles raw passwords.
 */
export async function requireAuth(
  req: AuthenticatedRequest,
  _res: Response,
  next: NextFunction
): Promise<void> {
  try {
    const header = req.headers.authorization;
    if (!header || !header.startsWith("Bearer ")) {
      throw new ApiError(401, "Missing or malformed Authorization header");
    }

    const idToken = header.substring("Bearer ".length);
    // checkRevoked: a signed-out or disabled account is refused at once, not when its token expires.
    const decoded = await getAuth().verifyIdToken(idToken, true);
    req.uid = decoded.uid;
    req.userEmail = decoded.email;
    next();
  } catch (err) {
    if (err instanceof ApiError) {
      next(err);
      return;
    }
    next(new ApiError(401, "Invalid or expired authentication token"));
  }
}
