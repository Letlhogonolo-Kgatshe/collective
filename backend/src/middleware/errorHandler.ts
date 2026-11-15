import { NextFunction, Request, Response } from "express";
import { logger } from "../utils/logger";

export class ApiError extends Error {
  statusCode: number;

  constructor(statusCode: number, message: string) {
    super(message);
    this.statusCode = statusCode;
    this.name = "ApiError";
  }
}

export function notFoundHandler(req: Request, res: Response): void {
  res.status(404).json({ error: `Route not found: ${req.method} ${req.originalUrl}` });
}

// Express only treats a 4-arg handler as error-handling middleware, so
// `_next` must stay in the signature even though it's unused (see
// argsIgnorePattern in .eslintrc.json).
export function errorHandler(
  err: Error,
  req: Request,
  res: Response,
  _next: NextFunction
): void {
  const statusCode = err instanceof ApiError ? err.statusCode : httpStatusOf(err);
  if (statusCode >= 500) {
    logger.error(err.message, { stack: err.stack, path: req.originalUrl });
  } else {
    logger.warn(err.message, { path: req.originalUrl });
  }
  // Only our own messages reach the client - a database or library error
  // can carry internal details, so it becomes a generic one.
  let message = "Internal server error";
  if (err instanceof ApiError && statusCode < 500) message = err.message;
  else if (statusCode === 413) message = "Request body too large";
  else if (statusCode < 500) message = "Bad request";
  res.status(statusCode).json({ error: message });
}

/** body-parser and similar middleware put the HTTP status on the error (e.g. 400 bad JSON, 413 too large). */
function httpStatusOf(err: Error): number {
  const status = (err as { status?: unknown }).status;
  return typeof status === "number" && status >= 400 && status < 600 ? status : 500;
}

/** Wraps an async route handler so thrown/rejected errors reach errorHandler. */
export function asyncHandler(
  fn: (req: Request, res: Response, next: NextFunction) => Promise<unknown>
) {
  return (req: Request, res: Response, next: NextFunction): void => {
    Promise.resolve(fn(req, res, next)).catch(next);
  };
}
