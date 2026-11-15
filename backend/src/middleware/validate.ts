import { NextFunction, Request, Response } from "express";
import { ApiError } from "./errorHandler";

/**
 * Small dependency-free body validator. Given a list of required field
 * names, returns an Express middleware that 400s when any are missing.
 * Kept intentionally lightweight rather than pulling in a schema library
 * for a student-scale API surface.
 */
export function requireFields(fields: string[]) {
  return (req: Request, _res: Response, next: NextFunction): void => {
    const missing = fields.filter((field) => {
      const value = req.body?.[field];
      return value === undefined || value === null || value === "";
    });

    if (missing.length > 0) {
      next(new ApiError(400, `Missing required field(s): ${missing.join(", ")}`));
      return;
    }
    next();
  };
}
