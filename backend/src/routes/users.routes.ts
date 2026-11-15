import { Router } from "express";
import {
  awardGamification,
  getUserById,
  getUsers,
  rateUser,
  updateUser,
} from "../controllers/users.controller";
import { requireAuth } from "../middleware/auth";
import { requireAdmin } from "../middleware/requireAdmin";

const router = Router();

// Admin-only: returns every student's full profile, so it's gated rather
// than left open to any signed-in user.
router.get("/", requireAuth, requireAdmin, getUsers);
router.get("/:id", requireAuth, getUserById);
router.put("/:id", requireAuth, updateUser);
router.post("/:id/award", requireAuth, awardGamification);
router.post("/:id/rate", requireAuth, rateUser);

export default router;
