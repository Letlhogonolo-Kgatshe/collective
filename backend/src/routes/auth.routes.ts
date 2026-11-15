import { Router } from "express";
import { login, logout, register } from "../controllers/auth.controller";
import { requireAuth } from "../middleware/auth";

const router = Router();

router.post("/register", requireAuth, register);
router.post("/login", requireAuth, login);
router.post("/logout", requireAuth, logout);

export default router;
