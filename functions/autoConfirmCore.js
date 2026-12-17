"use strict";

const DATABASE_ID = "ai-studio-android-painelde-34187ec9-e7b2-4f29-94d8-800cab9266f7";
const ADMIN_EMAILS = new Set(["becca2julia@gmail.com"]);
const AUTO_APPOINTMENT_PREFIX = "auto_";
const AUTO_CLIENT_PREFIX = "cli_auto_";
const AUTO_ORDER_TX_PREFIX = "order_";
const AUTO_ADVANCE_PIX_TX_PREFIX = "advpix_";

function normalizeBrazilDigits(phone) {
  const digits = String(phone || "").replace(/\D+/g, "");
  if (digits.startsWith("55") && digits.length >= 12) {
    return digits.slice(2);
  }
  return digits;
}

function toBrazilIsoDate(nowMs = Date.now()) {
  try {
    return new Intl.DateTimeFormat("sv-SE", { timeZone: "America/Sao_Paulo" }).format(new Date(nowMs));
  } catch (_) {
    return new Date(nowMs - 3 * 3600 * 1000).toISOString().slice(0, 10);
  }
}

function clampInt(val, min, max, fallback) {
  const num = Number(val);
  if (!Number.isFinite(num)) return fallback;
  return Math.max(min, Math.min(max, Math.round(num)));
}

function nonNegativeNumber(val, fallback = 0) {
  const num = Number(val);
  if (!Number.isFinite(num) || num < 0) return fallback;
  return num;
}

function timeToMinutes(timeStr) {
  const parts = String(timeStr || "").trim().split(":");
  const h = Number.parseInt(parts[0], 10);
  const m = Number.parseInt(parts[1], 10);
  const safeH = Number.isFinite(h) ? Math.max(0, Math.min(23, h)) : 0;
  const safeM = Number.isFinite(m) ? Math.max(0, Math.min(59, m)) : 0;
  return safeH * 60 + safeM;
}

function isIntervalOverlap(start1, end1, start2, end2) {
  return start1 < end2 && end1 > start2;
}

function isBusinessPlanType(planType) {
  return typeof planType === "string" && /^business.*/i.test(planType.trim());
}

function hasActiveBusinessPlan(subData, ownerEmail = "", nowMs = Date.now()) {
  if (typeof ownerEmail === "string" && ADMIN_EMAILS.has(ownerEmail.trim().toLowerCase())) {
    return true;
  }
  if (!subData || typeof subData !== "object") return false;
  const status = subData.status;
  if (status === "active") {
    if (!isBusinessPlanType(subData.planType)) return false;
    const validUntil = subData.validUntil;
    if (validUntil == null) return true;
    return typeof validUntil === "number" && (validUntil <= 0 || nowMs <= validUntil);
  }
  if (status === "trial_business") {
    const pt = subData.planType;
    const validPlanField =
      pt == null || pt === "" || pt === "trial" || isBusinessPlanType(pt);
    if (!validPlanField) return false;
    return typeof subData.trialEndDate === "number" && nowMs <= subData.trialEndDate;
  }
  return false;
}

function resolveEffectivePrice(item) {
  if (!item || typeof item !== "object") return 0;
  const regular = nonNegativeNumber(item.price, 0);
  const promo = nonNegativeNumber(item.promoPrice, 0);
  if (item.promoEnabled === true && promo > 0 && promo < regular) {
    return Number(promo.toFixed(2));
  }
  return Number(regular.toFixed(2));
}

function computeItemAdvanceDeposit(item, unitPrice = null) {
  if (!item || typeof item !== "object" || item.advanceEnabled !== true) return 0;
  const basePrice = nonNegativeNumber(
    unitPrice != null ? unitPrice : resolveEffectivePrice(item),
    0
  );
  const advVal = nonNegativeNumber(item.advanceValue, 0);
  if (basePrice <= 0 || advVal <= 0) return 0;
  const advType = String(item.advanceType || "fixed").trim().toLowerCase();
  const raw =
    advType === "percent"
      ? basePrice * (Math.min(100, Math.max(0, advVal)) / 100)
      : Math.min(basePrice, advVal);
  return Number(raw.toFixed(2));
}

function resolveRequestServices(requestData, ownerServices = []) {
  const req = requestData || {};
  const serviceList = Array.isArray(ownerServices) ? ownerServices : [];
  const rawEntries = Array.isArray(req.services) ? req.services : [];

  let entries = [];
  let expectedAdvanceAmount = 0;
  let matchedCatalogCount = 0;

  if (rawEntries.length > 0) {
    entries = rawEntries
      .map((item) => {
        if (!item || typeof item !== "object") return null;
        const rawId = String(item.serviceId || item.id || "").trim();
        const rawName = String(item.name || "").trim();
        const matched = serviceList.find(
          (s) =>
            (rawId && String(s.id || "").trim() === rawId) ||
            (rawName && String(s.name || "").trim().toLowerCase() === rawName.toLowerCase())
        );
        const name = String(matched?.name || rawName).trim();
        if (!name) return null;
        const unitPrice = matched
          ? resolveEffectivePrice(matched)
          : nonNegativeNumber(item.price, 0);
        if (matched) {
          matchedCatalogCount += 1;
          expectedAdvanceAmount += computeItemAdvanceDeposit(matched, unitPrice);
        }
        return {
          serviceId: String(matched?.id || rawId).trim(),
          name,
          price: unitPrice,
          durationMinutes: clampInt(matched?.durationMinutes ?? item.durationMinutes, 5, 720, 30),
        };
      })
      .filter(Boolean);
  } else {
    const reqServiceId = String(req.serviceId || "").trim();
    const reqServiceName = String(req.serviceName || "").trim();
    const matched = serviceList.find(
      (s) =>
        (reqServiceId && String(s.id || "").trim() === reqServiceId) ||
        (reqServiceName && String(s.name || "").trim().toLowerCase() === reqServiceName.toLowerCase())
    );
    const name = String(matched?.name || reqServiceName).trim();
    if (name) {
      const unitPrice = matched
        ? resolveEffectivePrice(matched)
        : nonNegativeNumber(req.servicePrice, 0);
      if (matched) {
        matchedCatalogCount += 1;
        expectedAdvanceAmount += computeItemAdvanceDeposit(matched, unitPrice);
      }
      entries = [
        {
          serviceId: String(matched?.id || reqServiceId).trim(),
          name,
          price: unitPrice,
          durationMinutes: clampInt(matched?.durationMinutes ?? req.durationMinutes, 5, 720, 30),
        },
      ];
    }
  }

  const resolvedDuration =
    entries.length > 0
      ? clampInt(
          entries.reduce((acc, e) => acc + clampInt(e.durationMinutes, 5, 720, 30), 0),
          5,
          720,
          30
        )
      : clampInt(req.durationMinutes, 5, 720, 30);

  const resolvedPrice =
    entries.length > 0
      ? Number(entries.reduce((acc, e) => acc + nonNegativeNumber(e.price, 0), 0).toFixed(2))
      : nonNegativeNumber(req.servicePrice, 0);

  const resolvedServiceName =
    entries.map((e) => e.name).join(" + ") || String(req.serviceName || "").trim() || "Serviço";

  return {
    entries,
    resolvedDuration,
    resolvedPrice,
    resolvedServiceName,
    servicesJson: entries.length > 0 ? JSON.stringify(entries) : "",
    expectedAdvanceAmount: Number(expectedAdvanceAmount.toFixed(2)),
    matchedCatalogCount,
  };
}

function resolveRequestProducts(requestData, ownerProducts = [], { strictCatalog = false } = {}) {
  const req = requestData || {};
  const productList = Array.isArray(ownerProducts) ? ownerProducts : [];
  const rawEntries = Array.isArray(req.products) ? req.products : [];

  const entries = [];
  const stockIssues = [];
  const qtyByProductId = {};
  let expectedAdvanceAmount = 0;
  let matchedCatalogCount = 0;

  for (const item of rawEntries) {
    if (!item || typeof item !== "object") continue;
    const rawId = String(item.productId || item.id || "").trim();
    const rawName = String(item.name || "").trim();
    if (!rawId && !rawName) continue;

    const matched = productList.find(
      (p) =>
        (rawId && String(p.id || "").trim() === rawId) ||
        (rawName && String(p.name || "").trim().toLowerCase() === rawName.toLowerCase())
    );

    const qty = clampInt(item.qty, 1, 999, 1);

    if (strictCatalog && !matched) {
      stockIssues.push(`O produto "${rawName || rawId}" não está mais disponível.`);
      continue;
    }

    if (matched && matched.forSale === false) {
      stockIssues.push(`O produto "${String(matched.name || rawName).trim()}" não está mais à venda.`);
      continue;
    }

    const name = String(matched?.name || rawName).trim();
    if (!name) continue;

    const resolvedId = String(matched?.id || rawId).trim();
    const catalogUnitPrice = matched ? resolveEffectivePrice(matched) : 0;
    const unitPrice =
      matched && catalogUnitPrice > 0
        ? catalogUnitPrice
        : nonNegativeNumber(item.unitPrice ?? item.price, 0);

    if (matched) {
      matchedCatalogCount += 1;
      expectedAdvanceAmount += computeItemAdvanceDeposit(matched, unitPrice) * qty;
    }

    const existingIdx = entries.findIndex(
      (e) =>
        (resolvedId && e.productId === resolvedId) ||
        (!resolvedId && e.name.toLowerCase() === name.toLowerCase())
    );
    if (existingIdx >= 0) {
      entries[existingIdx].qty += qty;
    } else {
      entries.push({
        productId: resolvedId,
        name,
        unitPrice,
        qty,
      });
    }

    if (resolvedId) {
      qtyByProductId[resolvedId] = (qtyByProductId[resolvedId] || 0) + qty;
    }
  }

  for (const [pid, neededQty] of Object.entries(qtyByProductId)) {
    const matched = productList.find((p) => String(p.id || "").trim() === pid);
    if (!matched) continue;
    const available = Math.max(0, Math.round(Number(matched.qty || 0)));
    if (available < neededQty) {
      stockIssues.push(
        `Estoque insuficiente para ${String(matched.name || "produto").trim()} (disponível: ${available}).`
      );
    }
  }

  const productsTotal = Number(
    entries.reduce((acc, e) => acc + nonNegativeNumber(e.unitPrice, 0) * clampInt(e.qty, 1, 999, 1), 0).toFixed(2)
  );
  const productsLabel = entries
    .map((e) => (e.qty > 1 ? `${e.qty}x ${e.name}` : e.name))
    .join(" + ");

  return {
    entries,
    productsTotal,
    productsJson: entries.length > 0 ? JSON.stringify(entries) : "",
    productsLabel,
    qtyByProductId,
    stockIssues,
    expectedAdvanceAmount: Number(expectedAdvanceAmount.toFixed(2)),
    matchedCatalogCount,
  };
}

function resolveExpectedRequestAdvance({
  settings = null,
  profile = null,
  req = {},
  resolvedServices = null,
  resolvedProducts = null,
}) {
  const pixEnabled = settings
    ? settings.pixEnabled === true
    : profile?.pixEnabled === true;
  if (!pixEnabled) return 0;

  const grandTotal = Number(
    (
      nonNegativeNumber(resolvedServices?.resolvedPrice, 0) +
      nonNegativeNumber(resolvedProducts?.productsTotal, 0)
    ).toFixed(2)
  );
  const srvDeposit = nonNegativeNumber(resolvedServices?.expectedAdvanceAmount, 0);
  const prodDeposit = nonNegativeNumber(resolvedProducts?.expectedAdvanceAmount, 0);
  const catalogDeposit = Number((srvDeposit + prodDeposit).toFixed(2));
  const matchedAny =
    Number(resolvedServices?.matchedCatalogCount || 0) > 0 ||
    Number(resolvedProducts?.matchedCatalogCount || 0) > 0;

  if (catalogDeposit > 0) {
    return grandTotal > 0 ? Math.min(grandTotal, catalogDeposit) : catalogDeposit;
  }
  if (!matchedAny) {
    const reqAdv = nonNegativeNumber(req?.advanceAmount, 0);
    if (reqAdv > 0) {
      return grandTotal > 0 ? Math.min(grandTotal, reqAdv) : reqAdv;
    }
  }
  return 0;
}

function hasScheduleConflict({
  date,
  startTime,
  durationMinutes,
  professionalId = null,
  appointments = [],
  blockedTimes = [],
  clientsById = new Map(),
}) {
  const startMins = timeToMinutes(startTime);
  const endMins = startMins + clampInt(durationMinutes, 5, 720, 30);
  const targetProfId = String(professionalId || "").trim() || null;

  for (const appt of appointments) {
    if (!appt || typeof appt !== "object") continue;
    if (String(appt.date || "").trim() !== String(date || "").trim()) continue;
    if (String(appt.status || "").trim().toLowerCase() === "cancelado") continue;

    const existingProfId = String(appt.professionalId || "").trim() || null;
    const sameLane = !targetProfId || !existingProfId || existingProfId === targetProfId;
    if (!sameLane) continue;

    const aStart = timeToMinutes(appt.time);
    const aDuration = clampInt(appt.duration ?? appt.durationMinutes, 5, 720, 60);
    const aEnd = aStart + aDuration;

    if (isIntervalOverlap(startMins, endMins, aStart, aEnd)) {
      const client = clientsById instanceof Map ? clientsById.get(appt.clientId) : null;
      const clientName =
        String(client?.name || appt.clientNameSnapshot || "Cliente").trim() || "Cliente";
      const profName = String(appt.professionalNameSnapshot || "").trim();
      const profSuffix = profName ? ` com ${profName}` : "";
      const svc = String(appt.service || appt.serviceName || "Serviço").trim();
      return {
        hasConflict: true,
        reason: `Agendamento de ${clientName}${profSuffix} às ${appt.time} (${svc})`,
      };
    }
  }

  for (const block of blockedTimes) {
    if (!block || typeof block !== "object") continue;
    if (String(block.date || "").trim() !== String(date || "").trim()) continue;
    const bStart = timeToMinutes(block.startTime);
    const bEnd = timeToMinutes(block.endTime);
    if (bEnd <= bStart) continue;

    if (isIntervalOverlap(startMins, endMins, bStart, bEnd)) {
      const reasonText = String(block.reason || "").trim();
      return {
        hasConflict: true,
        reason: `Horário bloqueado (${block.startTime} - ${block.endTime})${reasonText ? `: ${reasonText}` : ""}`,
      };
    }
  }

  return { hasConflict: false, reason: null };
}

function pickClientMatch(existingClients, clientName, clientPhone) {
  const list = Array.isArray(existingClients) ? existingClients.filter((c) => c && !c.archived) : [];
  const targetDigits = normalizeBrazilDigits(clientPhone);
  const trimmedName = String(clientName || "").trim().toLowerCase();
  const trimmedPhone = String(clientPhone || "").trim();

  return (
    list.find((existing) => {
      const existingDigits = normalizeBrazilDigits(existing.phone);
      if (targetDigits.length >= 8 && existingDigits.length >= 8) {
        return existingDigits === targetDigits;
      }
      return (
        String(existing.name || "").trim().toLowerCase() === trimmedName &&
        String(existing.phone || "").trim() === trimmedPhone
      );
    }) || null
  );
}

function buildAutoClientDoc({
  clientId,
  clientName,
  clientPhone,
  notes = "Cadastrado via agendamento automático por link",
  ownerUid,
  nowMs,
}) {
  return {
    id: clientId,
    name: String(clientName || "").trim().slice(0, 80),
    phone: String(clientPhone || "").trim().slice(0, 20),
    type: "novo",
    notes: String(notes || "Cadastrado via agendamento automático por link").trim().slice(0, 200),
    createdAt: nowMs,
    updatedAt: nowMs,
    archived: false,
    ownerUid,
  };
}

function buildAutoAppointmentDoc({
  appointmentId,
  clientId,
  clientNameSnapshot,
  resolvedServiceName,
  servicesJson,
  entries,
  products = [],
  productsJson = "",
  productsTotal = 0,
  stockDeducted = false,
  date,
  time,
  duration,
  value,
  paidValue = 0,
  paymentStatus = "pendente",
  paidAt = null,
  notes,
  professionalId,
  professionalNameSnapshot,
  commissionPercent,
  ownerUid,
  nowMs,
}) {
  const normalizedProducts = Array.isArray(products) ? products : [];
  const doc = {
    id: appointmentId,
    clientId,
    service: resolvedServiceName,
    serviceName: resolvedServiceName,
    date,
    time,
    duration,
    value,
    paidValue: nonNegativeNumber(paidValue, 0),
    status: "agendado",
    paymentStatus: String(paymentStatus || "pendente"),
    notes: String(notes || "").trim().slice(0, 300),
    createdAt: nowMs,
    updatedAt: nowMs,
    ownerUid,
    servicesJson,
    services: entries,
    productsJson: String(productsJson || ""),
    productsTotal: nonNegativeNumber(productsTotal, 0),
    stockDeducted: Boolean(stockDeducted),
    clientNameSnapshot: String(clientNameSnapshot || "").trim(),
    professionalId: professionalId || null,
    professionalNameSnapshot: String(professionalNameSnapshot || "").trim(),
  };
  if (typeof paidAt === "number" && Number.isFinite(paidAt) && paidAt > 0) {
    doc.paidAt = paidAt;
  }
  if (normalizedProducts.length > 0) {
    doc.products = normalizedProducts;
  }
  if (typeof commissionPercent === "number" && Number.isFinite(commissionPercent)) {
    doc.commissionPercent = commissionPercent;
  }
  return doc;
}

function buildAutoProductOrderTransactionDoc({
  transactionId,
  clientId,
  clientName,
  productsLabel,
  productsTotal,
  paymentMethod = "Online / Retirada",
  descOverride = "",
  ownerUid,
  nowMs,
  dateIso,
}) {
  const cleanClientName = String(clientName || "").trim();
  const cleanLabel = String(productsLabel || "Produtos").trim();
  const desc = descOverride
    ? String(descOverride).trim()
    : cleanClientName
      ? `Pedido online (${cleanClientName}) — ${cleanLabel}`
      : `Pedido online — ${cleanLabel}`;
  return {
    id: transactionId,
    type: "entrada",
    desc: desc.slice(0, 200),
    value: nonNegativeNumber(productsTotal, 0),
    date: dateIso || toBrazilIsoDate(nowMs),
    clientId,
    paymentMethod: String(paymentMethod || "Online / Retirada"),
    appointmentId: transactionId,
    auto: true,
    createdAt: nowMs,
    ownerUid,
    clientNameSnapshot: cleanClientName,
  };
}

function buildAutoAdvancePixTransactionDoc({
  transactionId,
  clientId,
  clientName,
  descLabel,
  amount,
  appointmentId,
  ownerUid,
  nowMs,
  dateIso,
}) {
  const cleanClientName = String(clientName || "").trim();
  const cleanLabel = String(descLabel || "Agendamento").trim();
  const desc = cleanClientName
    ? `Sinal PIX (${cleanClientName}) — ${cleanLabel}`
    : `Sinal PIX — ${cleanLabel}`;
  return {
    id: transactionId,
    type: "entrada",
    desc: desc.slice(0, 200),
    value: nonNegativeNumber(amount, 0),
    date: dateIso || toBrazilIsoDate(nowMs),
    clientId,
    paymentMethod: "Pix",
    appointmentId: String(appointmentId || transactionId),
    auto: true,
    createdAt: nowMs,
    ownerUid,
    clientNameSnapshot: cleanClientName,
  };
}

function appendBusySlot(existingBusySlots, newSlot) {
  const list = Array.isArray(existingBusySlots) ? existingBusySlots : [];
  const normalizedNew = {
    date: String(newSlot.date || "").trim(),
    startTime: String(newSlot.startTime || "").trim(),
    durationMinutes: clampInt(newSlot.durationMinutes, 5, 720, 30),
    professionalId: String(newSlot.professionalId || "").trim(),
  };

  const combined = [...list, normalizedNew].filter(
    (s) => s && typeof s === "object" && s.date && s.startTime
  );

  const deduped = [];
  const seen = new Set();
  for (const s of combined) {
    const clean = {
      date: String(s.date).trim(),
      startTime: String(s.startTime).trim(),
      durationMinutes: clampInt(s.durationMinutes, 5, 720, 30),
      professionalId: String(s.professionalId || "").trim(),
    };
    const key = `${clean.date}|${clean.startTime}|${clean.durationMinutes}|${clean.professionalId}`;
    if (!seen.has(key)) {
      seen.add(key);
      deduped.push(clean);
    }
  }

  deduped.sort((a, b) => {
    if (a.date !== b.date) return a.date.localeCompare(b.date);
    return a.startTime.localeCompare(b.startTime);
  });

  return deduped.slice(0, 400);
}

module.exports = {
  DATABASE_ID,
  ADMIN_EMAILS,
  AUTO_APPOINTMENT_PREFIX,
  AUTO_CLIENT_PREFIX,
  AUTO_ORDER_TX_PREFIX,
  AUTO_ADVANCE_PIX_TX_PREFIX,
  normalizeBrazilDigits,
  toBrazilIsoDate,
  clampInt,
  nonNegativeNumber,
  timeToMinutes,
  isIntervalOverlap,
  isBusinessPlanType,
  hasActiveBusinessPlan,
  resolveEffectivePrice,
  computeItemAdvanceDeposit,
  resolveRequestServices,
  resolveRequestProducts,
  resolveExpectedRequestAdvance,
  hasScheduleConflict,
  pickClientMatch,
  buildAutoClientDoc,
  buildAutoAppointmentDoc,
  buildAutoProductOrderTransactionDoc,
  buildAutoAdvancePixTransactionDoc,
  appendBusySlot,
};
