import { Router } from "express";
import { notify } from "../controllers/notify.controller";
import { requireAuth } from "../middleware/auth";
import { rateLimit } from "../middleware/rateLimit";

const router = Router();

router.post("/", requireAuth, rateLimit(30, 60_000), notify);

export default router;
