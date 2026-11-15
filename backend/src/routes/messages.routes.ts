import { Router } from "express";
import { getConversations, getMessages, sendMessage } from "../controllers/messages.controller";
import { requireAuth } from "../middleware/auth";
import { requireFields } from "../middleware/validate";

const router = Router();

router.get("/conversations", requireAuth, getConversations);
router.get("/", requireAuth, getMessages);
router.post("/", requireAuth, requireFields(["receiverId", "message"]), sendMessage);

export default router;
