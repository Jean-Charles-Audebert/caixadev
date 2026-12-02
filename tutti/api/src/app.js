/**
 * Application Express de l'API membres (sans démarrage du serveur : utilisée aussi par les tests).
 */
const express = require("express");
const cookieParser = require("cookie-parser");
const { errorHandler, HttpError } = require("../../shared/http");
const { config } = require("./config");
const { lightsEnabled, publicOrganisation } = require("./config/organisation");
const { brandLogoSvg } = require("./lib/brand");
const { router: authRouter } = require("./routes/auth");
const { router: demoRouter } = require("./routes/demo");
const { router: membersRouter, avatarsRouter } = require("./routes/members");
const { router: instrumentsRouter } = require("./routes/instruments");
const { router: repairsRouter } = require("./routes/repairs");
const { router: notificationsRouter } = require("./routes/notifications");
const { router: lightsRouter } = require("./routes/lights");
const { router: adminRouter } = require("./routes/admin");

const createApp = () => {
  const app = express();
  app.disable("x-powered-by");
  app.set("trust proxy", config.trustProxy);

  app.use(express.json({ limit: "100kb" }));
  app.use(cookieParser());

  // Réponses de l'API : jamais mises en cache, jamais interprétées comme autre chose que du JSON
  app.use("/api", (req, res, next) => {
    res.set("Cache-Control", "no-store");
    res.set("X-Content-Type-Options", "nosniff");
    next();
  });

  app.get("/api/health", (req, res) => res.json({ status: "OK", demo: config.demo.enabled }));
  // Identité de l'organisation et options (publique : affichée avant la connexion)
  app.get("/api/config", (req, res) =>
    res.json({ organisation: publicOrganisation(), demo: { enabled: config.demo.enabled, public: config.demo.public } })
  );
  app.get("/api/brand/logo.svg", (req, res) => {
    res.set("Cache-Control", "public, max-age=3600");
    res.type("image/svg+xml").send(brandLogoSvg());
  });
  app.use("/api/auth", authRouter);
  app.use("/api/members", membersRouter);
  app.use("/api/avatars", avatarsRouter);
  app.use("/api/instruments", instrumentsRouter);
  app.use("/api/repairs", repairsRouter);
  app.use("/api/notifications", notificationsRouter);
  if (lightsEnabled) app.use("/api/lights", lightsRouter);
  app.use("/api/admin", adminRouter);
  if (config.demo.enabled) app.use("/api/demo", demoRouter);

  app.use("/api", (req, res, next) => next(new HttpError(404, "Ressource introuvable")));
  app.use(errorHandler(config.IS_PRODUCTION));
  return app;
};

module.exports = { createApp };
