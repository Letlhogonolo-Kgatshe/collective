import dotenv from "dotenv";
dotenv.config();

import { createApp } from "./app";
import { isDatabaseEmpty, seedDatabase } from "./seed/seed";
import { logger } from "./utils/logger";

const PORT = Number(process.env.PORT) || 3000;

const app = createApp();

/**
 * Seeds the sample data into an empty project, but only when asked to with
 * SEED_ON_STARTUP=true. The sample accounts share a published password, so a
 * deployed API must never create them on its own (use `npm run seed` instead).
 */
async function maybeSeedOnStartup(): Promise<void> {
  if (process.env.SEED_ON_STARTUP !== "true") return;
  try {
    if (await isDatabaseEmpty()) {
      logger.info("No users found - seeding sample data (SEED_ON_STARTUP=true)");
      await seedDatabase();
      logger.info("Seed complete - see README > Test accounts for the sign-ins");
    }
  } catch (err) {
    const error = err instanceof Error ? { message: err.message, stack: err.stack } : err;
    logger.warn("Startup seed check failed (continuing without seeding)", error);
  }
}

maybeSeedOnStartup().finally(() => {
  app.listen(PORT, () => {
    logger.info(`Collective API listening on port ${PORT}`);
  });
});
