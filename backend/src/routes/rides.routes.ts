import { Router } from "express";
import {
  createRide,
  deleteRide,
  getRideById,
  getRides,
  updateRide,
} from "../controllers/rides.controller";
import { requireAuth } from "../middleware/auth";
import { requireFields } from "../middleware/validate";

const router = Router();

router.get("/", requireAuth, getRides);
router.get("/:id", requireAuth, getRideById);
router.post(
  "/",
  requireAuth,
  requireFields(["pickupLocation", "destination", "date", "time", "availableSeats", "price"]),
  createRide
);
router.put("/:id", requireAuth, updateRide);
router.delete("/:id", requireAuth, deleteRide);

export default router;
