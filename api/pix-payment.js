"use strict";

const {
  resolveRequestServices,
  resolveRequestProducts,
  resolveExpectedRequestAdvance,
  nonNegativeNumber,
} = require("../functions/autoConfirmCore");
const { processBookingRequestCreated } = require("../functions/bookingProcessor");
const autoConfirmModule = require("./auto-confirm");

const SLUG_REGEX = /^[a-z0-9][a-z0-9-]{2,39}$/;
const REQUEST_ID_REGEX = /^[A-Za-z0-9_-]{8,128}$/;
const PAYMENT_ID_REGEX = /^[A-Za-z0-9_-]{1,64}$/;
const MAX_BODY_BYTES = 16384;
const RATE_LIMIT_WINDOW_MS = 60_000;
const RATE_LIMIT_MAX_REQUESTS = 35;

const pixRateBucket = new Map();

function getDefaultFirebaseContext() {
  return autoConfirmModule.loadServiceAccountFromEnv
    ? (() => {
        // Reuse the singleton Firebase Admin initialization from auto-confirm.js
        const serviceAccount = autoConfirmModule.loadServiceAccountFromEnv(process.env);
        if (!serviceAccount) return null;
        const { DATABASE_ID } = require("../functions/autoConfirmCore");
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
        return {
          db: getFirestore(app, DATABASE_ID),
          auth: getAuth(app),
          serverTimestamp: () => FieldValue.serverTimestamp(),
        };
      })()
    : null;
}

function getClientIp(req) {
  const fwd = req?.headers?.["x-forwarded-for"];
  if (typeof fwd === "string" && fwd.trim()) {
    return fwd.split(",")[0].trim();
  }
  return String(req?.socket?.remoteAddress || "unknown");
}

function isPixRateLimited(ip, nowMs, bucket = pixRateBucket) {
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
  if (rawBody == null || rawBody === "") return { data: {} };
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

function parseQueryParams(req) {
  if (req?.query && typeof req.query === "object") {
    return req.query;
  }
  try {
    const url = new URL(String(req?.url || "/"), "https://marqei.local");
    return Object.fromEntries(url.searchParams.entries());
  } catch (_) {
    return {};
  }
}

function setSecurityHeaders(res) {
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("X-Content-Type-Options", "nosniff");
}

function normalizeAccessToken(raw) {
  let clean = String(raw || "").trim();
  if ((clean.startsWith('"') && clean.endsWith('"')) || (clean.startsWith("'") && clean.endsWith("'"))) {
    clean = clean.slice(1, -1).trim();
  }
  clean = clean.replace(/^bearer\s+/i, "").trim();
  return clean;
}

function mapMercadoPagoCreateError(httpStatus, errBody) {
  const rawMsg = String(errBody?.message || "").trim();
  const causeList = Array.isArray(errBody?.cause) ? errBody.cause : [];
  const causeText = causeList
    .map((c) => `${c?.code || ""} ${c?.description || ""}`.trim())
    .join(" | ");
  const combined = `${rawMsg} ${causeText}`.toLowerCase();

  if (httpStatus === 401 || httpStatus === 403) {
    return {
      httpStatus: 400,
      status: "invalid_mercadopago_token",
      message: "Token do Mercado Pago inválido ou expirado. Confira se copiou o Access Token de produção (APP_USR-...) no app.",
    };
  }
  if (combined.includes("without key") || combined.includes("qr render") || combined.includes("financial identity") || combined.includes("key enabled")) {
    return {
      httpStatus: 400,
      status: "mercadopago_missing_pix_key",
      message: "A conta do Mercado Pago ainda não tem uma chave PIX cadastrada para gerar QR Code. Cadastre uma chave PIX no app do Mercado Pago e tente novamente.",
    };
  }
  if (combined.includes("collector") && combined.includes("payer")) {
    return {
      httpStatus: 400,
      status: "mercadopago_same_account",
      message: "Não é possível gerar cobrança PIX para a própria conta vendedora.",
    };
  }
  if (combined.includes("test") && combined.includes("credential")) {
    return {
      httpStatus: 400,
      status: "invalid_mercadopago_token",
      message: "Use o Access Token de produção do Mercado Pago (começa com APP_USR-), não o token de teste.",
    };
  }
  return {
    httpStatus: 502,
    status: "mercadopago_error",
    message: "O Mercado Pago recusou a geração do PIX agora. Verifique se a conta está verificada e com chave PIX ativa.",
  };
}

function computeAuthoritativeAdvance({
  settings,
  profile,
  reqData,
  ownerServices,
  ownerProducts,
}) {
  const requestType = String(reqData.requestType || "service_booking").trim();
  const isProductOrder = requestType === "product_order";
  const resolvedServices = isProductOrder
    ? null
    : resolveRequestServices(reqData, ownerServices);
  const resolvedProducts =
    isProductOrder || (Array.isArray(reqData.products) && reqData.products.length > 0)
      ? resolveRequestProducts(reqData, ownerProducts, { strictCatalog: false })
      : null;
  return resolveExpectedRequestAdvance({
    settings,
    profile,
    req: reqData,
    resolvedServices,
    resolvedProducts,
  });
}

async function verifyAndSettleMercadoPagoPayment({
  fb,
  slug,
  requestId,
  paymentId,
  reqData,
  requestRef,
  accessToken,
  expectedAmount,
  fetchImpl,
  nowMs,
  serverTimestamp,
}) {
  const mpRes = await fetchImpl(
    `https://api.mercadopago.com/v1/payments/${encodeURIComponent(paymentId)}`,
    {
      method: "GET",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        Accept: "application/json",
      },
    }
  );

  if (!mpRes.ok) {
    if (mpRes.status === 401 || mpRes.status === 403) {
      return {
        ok: false,
        httpStatus: 400,
        status: "invalid_mercadopago_token",
        message: "Token do Mercado Pago inválido ou expirado.",
      };
    }
    return {
      ok: true,
      httpStatus: 200,
      status: "pending",
      pixStatus: "awaiting_payment",
    };
  }

  const mpData = await mpRes.json();
  const mpStatus = String(mpData?.status || "").trim().toLowerCase();
  const externalRef = String(mpData?.external_reference || "").trim();
  const txAmount = nonNegativeNumber(mpData?.transaction_amount, 0);
  const expectedExternalRef = `${slug}:${requestId}`;

  if (externalRef !== expectedExternalRef) {
    return {
      ok: false,
      httpStatus: 400,
      status: "reference_mismatch",
      message: "Referência do pagamento não corresponde a esta solicitação.",
    };
  }

  if (mpStatus !== "approved") {
    return {
      ok: true,
      httpStatus: 200,
      status: mpStatus || "pending",
      pixStatus: "awaiting_payment",
    };
  }

  if (expectedAmount > 0 && txAmount < expectedAmount - 0.01) {
    return {
      ok: false,
      httpStatus: 400,
      status: "amount_mismatch",
      message: "Valor pago menor que o sinal configurado.",
    };
  }

  const settledAmount = Number((txAmount > 0 ? txAmount : expectedAmount).toFixed(2));
  const autoRes = await processBookingRequestCreated({
    db: fb.db,
    slug,
    requestId,
    nowMs,
    serverTimestamp,
    getOwnerEmail: fb.auth
      ? async (uid) => {
          const userRecord = await fb.auth.getUser(uid);
          return userRecord?.email || "";
        }
      : null,
    verifiedPixPaid: true,
    paidAmount: settledAmount,
    mpPaymentId: String(mpData?.id || paymentId),
  });

  if (autoRes.action === "skipped_manual_mode" || autoRes.action === "skipped_not_business_plan") {
    if (reqData.pixStatus !== "paid") {
      await requestRef.update({
        pixStatus: "paid",
        pixPaidAmount: settledAmount,
        mpPaymentId: String(mpData?.id || paymentId),
        pixPaidAt: reqData.pixPaidAt || nowMs,
        updatedAt: serverTimestamp,
      });
    }
    return {
      ok: true,
      httpStatus: 200,
      status: "paid",
      pixStatus: "paid",
      requestStatus: "pendente",
      paidAmount: settledAmount,
    };
  }

  const freshSnap = await requestRef.get();
  const freshReq = freshSnap.exists ? freshSnap.data() || {} : {};
  return {
    ok: true,
    httpStatus: 200,
    status: "paid",
    pixStatus: "paid",
    requestStatus: freshReq.status || "aprovado",
    appointmentId: freshReq.appointmentId || autoRes.appointmentId || null,
    transactionId: autoRes.transactionId || null,
    paidAmount: settledAmount,
  };
}

function createPixPaymentHandler({
  getFirebaseContext = getDefaultFirebaseContext,
  fetchImpl = (...args) => globalThis.fetch(...args),
  nowProvider = () => Date.now(),
  rateLimiter = isPixRateLimited,
} = {}) {
  return async function pixPaymentHandler(req, res) {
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
        message: "Muitas solicitações em sequência. Aguarde um minuto.",
      });
    }

    const query = parseQueryParams(req);
    const bodyResult = parseJsonBody(req.body);
    if (bodyResult && bodyResult.error === "payload_too_large") {
      return res.status(413).json({ ok: false, status: "payload_too_large" });
    }
    if (!bodyResult) {
      return res.status(400).json({ ok: false, status: "invalid_body" });
    }

    const body = bodyResult.data || {};
    const action = String(body.action || query.action || "").trim().toLowerCase();
    const slug = String(body.slug || query.slug || "").trim();
    const requestId = String(body.requestId || query.requestId || "").trim();

    if (!["create", "status", "webhook"].includes(action)) {
      return res.status(400).json({ ok: false, status: "invalid_action" });
    }
    if (!SLUG_REGEX.test(slug) || !REQUEST_ID_REGEX.test(requestId)) {
      return res.status(400).json({ ok: false, status: "invalid_parameters" });
    }

    const fb = getFirebaseContext();
    if (!fb || !fb.db) {
      return res.status(503).json({
        ok: false,
        status: "server_not_configured",
        message: "Serviço PIX automático não configurado no servidor.",
      });
    }

    const serverTimestamp =
      typeof fb.serverTimestamp === "function" ? fb.serverTimestamp() : nowMs;

    try {
      const profileRef = fb.db.collection("public_booking").doc(slug);
      const requestRef = profileRef.collection("requests").doc(requestId);
      const [profileSnap, requestSnap] = await Promise.all([
        profileRef.get(),
        requestRef.get(),
      ]);

      if (!profileSnap.exists || !requestSnap.exists) {
        return res.status(404).json({ ok: false, status: "not_found" });
      }

      const profile = profileSnap.data() || {};
      const reqData = requestSnap.data() || {};
      const ownerUid = String(reqData.ownerUid || profile.ownerUid || "").trim();

      if (!ownerUid || String(profile.ownerUid || "").trim() !== ownerUid) {
        return res.status(403).json({ ok: false, status: "owner_mismatch" });
      }

      const userRef = fb.db.collection("users").doc(ownerUid);
      const [mpDocSnap, settingsSnap, servicesSnap, productsSnap] = await Promise.all([
        userRef.collection("integrations").doc("mercadopago").get(),
        userRef.collection("settings").doc("1").get(),
        userRef.collection("services").get(),
        userRef.collection("products").get(),
      ]);

      const settings = settingsSnap.exists ? settingsSnap.data() || {} : null;
      const ownerServices = servicesSnap.docs.map((d) => ({ id: d.id, ...(d.data() || {}) }));
      const ownerProducts = productsSnap.docs.map((d) => ({ id: d.id, ...(d.data() || {}) }));
      const expectedAdvanceAmount = computeAuthoritativeAdvance({
        settings,
        profile,
        reqData,
        ownerServices,
        ownerProducts,
      });

      const accessToken = mpDocSnap.exists
        ? normalizeAccessToken(mpDocSnap.data()?.accessToken)
        : "";

      if (action === "create") {
        if (reqData.pixStatus === "paid") {
          return res.status(200).json({
            ok: true,
            status: "paid",
            pixStatus: "paid",
            requestStatus: reqData.status || "pendente",
            appointmentId: reqData.appointmentId || null,
            paidAmount: nonNegativeNumber(reqData.pixPaidAmount, expectedAdvanceAmount),
          });
        }
        if (reqData.status !== "pendente") {
          return res.status(409).json({
            ok: false,
            status: "request_not_pending",
            message: "Esta solicitação já foi processada.",
          });
        }
        if (profile.enabled !== true || expectedAdvanceAmount <= 0) {
          return res.status(400).json({
            ok: false,
            status: "no_advance_required",
            message: "Este pedido não possui sinal PIX configurado.",
          });
        }
        if (!accessToken) {
          return res.status(400).json({
            ok: false,
            status: "mercadopago_not_configured",
            message: "Pagamento automático Mercado Pago não configurado pelo estabelecimento.",
          });
        }
        if (reqData.mpPaymentId && reqData.mpQrCode) {
          return res.status(200).json({
            ok: true,
            status: "pending",
            pixStatus: "awaiting_payment",
            mpPaymentId: String(reqData.mpPaymentId),
            qrCode: String(reqData.mpQrCode),
            qrCodeBase64: String(reqData.mpQrCodeBase64 || ""),
            amount: expectedAdvanceAmount,
          });
        }

        const firstName =
          String(reqData.clientName || "Cliente").trim().split(/\s+/)[0] || "Cliente";
        const businessName = String(profile.businessName || settings?.businessName || "MARQEI").trim();
        const host = String(req?.headers?.["x-forwarded-host"] || req?.headers?.host || "").trim();
        const notificationUrl = host && /^[a-z0-9.-]+$/i.test(host)
          ? `https://${host}/api/pix-payment?action=webhook&slug=${encodeURIComponent(slug)}&requestId=${encodeURIComponent(requestId)}`
          : undefined;

        const mpPayload = {
          transaction_amount: expectedAdvanceAmount,
          description: `Sinal - ${businessName} - ${firstName}`.slice(0, 100),
          payment_method_id: "pix",
          external_reference: `${slug}:${requestId}`,
          payer: {
            email: "cliente@marqei.app",
            first_name: firstName.slice(0, 40),
          },
        };
        if (notificationUrl) {
          mpPayload.notification_url = notificationUrl;
        }

        const mpCreateRes = await fetchImpl("https://api.mercadopago.com/v1/payments", {
          method: "POST",
          headers: {
            Authorization: `Bearer ${accessToken}`,
            "Content-Type": "application/json",
            "X-Idempotency-Key": `marqei_${slug}_${requestId}`,
          },
          body: JSON.stringify(mpPayload),
        });

        if (!mpCreateRes.ok) {
          const mpErrBody = await mpCreateRes.json().catch(() => null);
          const mapped = mapMercadoPagoCreateError(mpCreateRes.status, mpErrBody);
          console.error("mercadopago create payment failed", {
            slug,
            requestId,
            mpStatus: mpCreateRes.status,
            mappedStatus: mapped.status,
            mpMessage: String(mpErrBody?.message || "").slice(0, 160),
          });
          return res.status(mapped.httpStatus).json({
            ok: false,
            status: mapped.status,
            message: mapped.message,
          });
        }

        const mpBody = await mpCreateRes.json();
        const txData = mpBody?.point_of_interaction?.transaction_data || {};
        const mpPaymentId = String(mpBody?.id || "").trim();
        const qrCode = String(txData?.qr_code || "").trim();
        const qrCodeBase64 = String(txData?.qr_code_base64 || "").trim();
        const ticketUrl = String(txData?.ticket_url || "").trim();

        if (!mpPaymentId || !qrCode) {
          return res.status(502).json({
            ok: false,
            status: "mercadopago_missing_qr",
            message: "Mercado Pago não retornou o código PIX Copia e Cola.",
          });
        }

        await requestRef.update({
          mpPaymentId,
          mpQrCode: qrCode,
          updatedAt: serverTimestamp,
        });

        return res.status(200).json({
          ok: true,
          status: "pending",
          pixStatus: "awaiting_payment",
          mpPaymentId,
          qrCode,
          qrCodeBase64,
          ticketUrl,
          amount: expectedAdvanceAmount,
        });
      }

      // action === "status" or action === "webhook"
      if (reqData.pixStatus === "paid") {
        return res.status(200).json({
          ok: true,
          status: "paid",
          pixStatus: "paid",
          requestStatus: reqData.status || "aprovado",
          appointmentId: reqData.appointmentId || null,
          paidAmount: nonNegativeNumber(reqData.pixPaidAmount, expectedAdvanceAmount),
        });
      }

      const candidatePaymentId = String(
        body?.data?.id ||
          body?.paymentId ||
          body?.id ||
          query["data.id"] ||
          query.paymentId ||
          query.id ||
          reqData.mpPaymentId ||
          ""
      ).trim();

      if (!candidatePaymentId || !PAYMENT_ID_REGEX.test(candidatePaymentId)) {
        return res.status(200).json({
          ok: true,
          status: "pending",
          pixStatus: "awaiting_payment",
        });
      }

      if (!accessToken) {
        return res.status(400).json({
          ok: false,
          status: "mercadopago_not_configured",
        });
      }

      const verifyRes = await verifyAndSettleMercadoPagoPayment({
        fb,
        slug,
        requestId,
        paymentId: candidatePaymentId,
        reqData,
        requestRef,
        accessToken,
        expectedAmount: expectedAdvanceAmount,
        fetchImpl,
        nowMs,
        serverTimestamp,
      });

      return res.status(verifyRes.httpStatus).json({
        ok: verifyRes.ok,
        status: verifyRes.status,
        pixStatus: verifyRes.pixStatus,
        requestStatus: verifyRes.requestStatus,
        appointmentId: verifyRes.appointmentId,
        transactionId: verifyRes.transactionId,
        paidAmount: verifyRes.paidAmount,
        message: verifyRes.message,
      });
    } catch (err) {
      console.error("pix-payment error", {
        action,
        slug,
        requestId,
        message: err?.message || "unknown_error",
      });
      return res.status(500).json({
        ok: false,
        status: "internal_error",
        message: "Não foi possível processar o PIX agora.",
      });
    }
  };
}

const handler = createPixPaymentHandler();
handler.createPixPaymentHandler = createPixPaymentHandler;
handler.computeAuthoritativeAdvance = computeAuthoritativeAdvance;
handler.isPixRateLimited = isPixRateLimited;

module.exports = handler;
