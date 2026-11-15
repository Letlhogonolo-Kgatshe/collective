import dotenv from "dotenv";
dotenv.config();

import { seedDatabase } from "../seed/seed";
import { SEED_ADMIN_EMAIL, seedStudents } from "../seed/seedData";
import { logger } from "../utils/logger";

seedDatabase()
  .then(() => {
    const sample = seedStudents.find((s) => s.email !== SEED_ADMIN_EMAIL);
    logger.info("Seed complete.");
    logger.info(
      `Log in as any seeded student with your SEED_PASSWORD, e.g. ${sample?.email} - or as the admin, ${SEED_ADMIN_EMAIL}`,
    );
  })
  .catch((err) => {
    const error = err instanceof Error ? { message: err.message, stack: err.stack } : err;
    logger.error("Seed failed", error);
    process.exitCode = 1;
  });
