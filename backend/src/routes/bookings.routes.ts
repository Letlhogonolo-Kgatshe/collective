import { Router } from "express";
import {
  cancelBooking,
  createBooking,
  getBookings,
  getIncomingBookings,
  updateBookingStatus,
} from "../controllers/bookings.controller";
import { requireAuth } from "../middleware/auth";

const router = Router();

router.post("/", requireAuth, createBooking);
router.get("/", requireAuth, getBookings);
// Declared before "/:id" style routes so "incoming" isn't read as an id.
router.get("/incoming", requireAuth, getIncomingBookings);
router.put("/:id", requireAuth, updateBookingStatus);
router.delete("/:id", requireAuth, cancelBooking);

export default router;
