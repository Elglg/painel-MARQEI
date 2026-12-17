"use strict";

const { DATABASE_ID } = require("../functions/autoConfirmCore");
const { processBookingRequestCreated } = require("../functions/bookingProcessor");

const SLUG_REGEX = /^[a-z0-9][a-z0-9-]{2,39}$/;
const REQUEST_ID_REGEX = /^[A-Za-z0-9_-]{8,128}$/;
const MAX_BODY_BYTES = 8192;
const RATE_LIMIT_WINDOW_MS = 60_000;
const RATE_LIMIT_MAX_REQUESTS = 20;

const rateBucket = new Map();

function loadServiceAccountFromEnv(env = process.env) {
  const rawJson = String(
    env.FIREBASE_SERVICE_ACCOUNT_JSON || env.GOOGLE_SERVICE_ACCOUNT_JSON || ""
  ).trim();

  if (rawJson) {
    let parsed = null;
    try {
      parsed = JSON.parse(rawJson);
    } catch (_) {
      try {
        const decoded = Buffer.from(rawJson, "base64").toString("utf8");
        parsed = JSON.parse(decoded);
      } catch (_) {
        return null;
      }
    }
    if (
      parsed &&
      typeof parsed === "object" &&
      typeof parsed.client_email === "string" &&
      typeof parsed.private_key === "string"
    ) {
      return {
        ...parsed,
        private_key: parsed.private_key.replace(/\\n/g, "\n"),
      };
    }
    return null;
  }

  const projectId = String(env.FIREBASE_PROJECT_ID || "").trim();
  const clientEmail = String(env.FIREBASE_CLIENT_EMAIL || "").trim();
  const privateKey = String(env.FIREBASE_PRIVATE_KEY || "").trim();
  if (projectId && clientEmail && privateKey) {
    return {
      project_id: projectId,
      client_email: clientEmail,
      private_key: privateKey.replace(/\\n/g, "\n"),
    };
  }
  return null;
}

let cachedFirebase = null;

function getDefaultFirebaseContext() {
  if (cachedFirebase) return cachedFirebase;

  const serviceAccount = loadServiceAccountFromEnv(process.env);
  if (!serviceAccount) {
    return null;
  }

  const { initializeApp, getApps, cert } = require("firebase-admin/app");
  const { getAuth } = require("firebase-admin/auth");
  const { getFirestore, FieldValue } = require("firebase-admin/firestore");

  const app =
    getApps().length > 0
      ? getApps()[0]
      : initializeApp({
          credential: cert(serviceAccount),
          projectId: serviceAccount.project_id || "gen-lang-client-0250943385",
        });

  cachedFirebase = {
    db: getFirestore(app, DATABASE_ID),
    auth: getAuth(app),
    serverTimestamp: () => FieldValue.serverTimestamp(),
  };
  return cachedFirebase;
}

function getClientIp(req) {
  const fwd = req?.headers?.["x-forwarded-for"];
  if (typeof fwd === "string" && fwd.trim()) {
    return fwd.split(",")[0].trim();
  }
  return String(req?.socket?.remoteAddress || "unknown");
}

function isRateLimited(ip, nowMs, bucket = rateBucket) {
  const cutoff = nowMs - RATE_LIMIT_WINDOW_MS;
  if (bucket.size > 500) {
    for (const [k, timestamps] of bucket.entries()) {
      const kept = timestamps.filter((t) => t > cutoff);
      if (kept.length === 0) bucket.delete(k);
      else bucket.set(k, kept);
    }
  }
  const existing = (bucket.get(ip) || []).filter((t) => t > cutoff);
  if (existing.length >= RATE_LIMIT_MAX_REQUESTS) {
    bucket.set(ip, existing);
    return true;
  }
  existing.push(nowMs);
  bucket.set(ip, existing);
  return false;
}

function parseJsonBody(rawBody) {
  if (rawBody == null) return null;
  if (typeof rawBody === "string") {
    if (Buffer.byteLength(rawBody, "utf8") > MAX_BODY_BYTES) return { error: "payload_too_large" };
    try {
      const parsed = JSON.parse(rawBody);
      return parsed && typeof parsed === "object" && !Array.isArray(parsed) ? { data: parsed } : null;
    } catch (_) {
      return null;
    }
  }
  if (Buffer.isBuffer(rawBody)) {
    if (rawBody.length > MAX_BODY_BYTES) return { error: "payload_too_large" };
    try {
      const parsed = JSON.parse(rawBody.toString("utf8"));
      return parsed && typeof parsed === "object" && !Array.isArray(parsed) ? { data: parsed } : null;
    } catch (_) {
      return null;
    }
  }
  if (typeof rawBody === "object" && !Array.isArray(rawBody)) {
    const serializedLen = Buffer.byteLength(JSON.stringify(rawBody), "utf8");
    if (serializedLen > MAX_BODY_BYTES) return { error: "payload_too_large" };
    return { data: rawBody };
  }
  return null;
}

function setSecurityHeaders(res) {
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("X-Content-Type-Options", "nosniff");
}

function createAutoConfirmHandler({
  getFirebaseContext = getDefaultFirebaseContext,
  nowProvider = () => Date.now(),
  rateLimiter = isRateLimited,
} = {}) {
  return async function autoConfirmHandler(req, res) {
    setSecurityHeaders(res);

    if (req.method !== "POST") {
      res.setHeader("Allow", "POST");
      return res.status(405).json({ ok: false, status: "method_not_allowed" });
    }

    const nowMs = nowProvider();
    const clientIp = getClientIp(req);
    if (rateLimiter(clientIp, nowMs)) {
      return res.status(429).json({
        ok: false,
        status: "rate_limited",
        message: "Muitas tentativas em sequência. Aguarde um minuto.",
      });
    }

    const bodyResult = parseJsonBody(req.body);
    if (bodyResult && bodyResult.error === "payload_too_large") {
      return res.status(413).json({ ok: false, status: "payload_too_large" });
    }
    const body = bodyResult?.data;
    if (!body) {
      return res.status(400).json({ ok: false, status: "invalid_body" });
    }

    const slug = typeof body.slug === "string" ? body.slug.trim() : "";
    const requestId = typeof body.requestId === "string" ? body.requestId.trim() : "";

    if (!SLUG_REGEX.test(slug) || !REQUEST_ID_REGEX.test(requestId)) {
      return res.status(400).json({ ok: false, status: "invalid_parameters" });
    }

    const fb = getFirebaseContext();
    if (!fb || !fb.db) {
      return res.status(503).json({
        ok: false,
        status: "server_not_configured",
        message: "Confirmação automática no servidor ainda não configurada.",
      });
    }

    try {
      const result = await processBookingRequestCreated({
        db: fb.db,
        slug,
        requestId,
        nowMs,
        serverTimestamp: typeof fb.serverTimestamp === "function" ? fb.serverTimestamp() : nowMs,
        getOwnerEmail: fb.auth
          ? async (uid) => {
              const userRecord = await fb.auth.getUser(uid);
              return userRecord?.email || "";
            }
          : null,
      });

      if (result.action === "confirmed") {
        const bodyOut = {
          ok: true,
          status: "confirmed",
          requestType: result.requestType || "service_booking",
        };
        if (result.appointmentId) bodyOut.appointmentId = result.appointmentId;
        if (result.transactionId) bodyOut.transactionId = result.transactionId;
        return res.status(200).json(bodyOut);
      }

      if (result.action === "skipped_not_pending") {
        if (result.status === "aprovado") {
          return res.status(200).json({
            ok: true,
            status: "already_confirmed",
          });
        }
        if (result.status === "recusado") {
          return res.status(409).json({
            ok: false,
            status: "rejected_conflict",
            message: "Este horário acabou de ser ocupado na agenda.",
          });
        }
      }

      if (result.action === "rejected_stock") {
        return res.status(409).json({
          ok: false,
          status: "rejected_stock",
          message: result.reason || "Estoque insuficiente para um ou mais produtos escolhidos.",
        });
      }

      if (result.action === "rejected_conflict") {
        return res.status(409).json({
          ok: false,
          status: "rejected_conflict",
          message: result.reason || "Este horário acabou de ser ocupado na agenda.",
        });
      }

      if (result.action === "skipped_awaiting_pix") {
        return res.status(200).json({
          ok: true,
          status: "awaiting_pix",
          expectedAdvanceAmount: result.expectedAdvanceAmount || 0,
        });
      }

      if (
        result.action === "skipped_manual_mode" ||
        result.action === "skipped_not_business_plan"
      ) {
        return res.status(200).json({
          ok: true,
          status: "pending_manual",
        });
      }

      return res.status(404).json({
        ok: false,
        status: result.action || "not_found",
      });
    } catch (err) {
      console.error("auto-confirm error", {
        slug,
        requestId,
        message: err?.message || "unknown_error",
      });
      return res.status(500).json({
        ok: false,
        status: "internal_error",
        message: "Não foi possível confirmar automaticamente neste instante.",
      });
    }
  };
}

const handler = createAutoConfirmHandler();
handler.createAutoConfirmHandler = createAutoConfirmHandler;
handler.loadServiceAccountFromEnv = loadServiceAccountFromEnv;
handler.isRateLimited = isRateLimited;

module.exports = handler;
