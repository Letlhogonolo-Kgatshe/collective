import { Router } from "express";
import {
  createService,
  deleteService,
  getServiceById,
  getServices,
  updateService,
} from "../controllers/services.controller";
import { requireAuth } from "../middleware/auth";
import { requireFields } from "../middleware/validate";

const router = Router();

router.get("/", requireAuth, getServices);
router.get("/:id", requireAuth, getServiceById);
router.post(
  "/",
  requireAuth,
  requireFields(["title", "description", "category", "price", "availability"]),
  createService
);
router.put("/:id", requireAuth, updateService);
router.delete("/:id", requireAuth, deleteService);

export default router;
