process.env.NODE_ENV = "test";
// The Part 1 REST endpoints are off by default (see src/app.ts); their tests need them.
process.env.ENABLE_LEGACY_ROUTES = "true";
